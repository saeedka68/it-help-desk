package com.example.data.network

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

enum class SshPromptKind {
    NONE,
    PASSWORD,
    CONFIRMATION
}

data class SshPromptState(
    val kind: SshPromptKind = SshPromptKind.NONE,
    val promptLine: String = ""
)

enum class SshTerminalLineKind {
    INFO,
    COMMAND,
    STDOUT,
    STDERR,
    ERROR
}

data class SshTerminalLine(
    val id: Long,
    val text: String,
    val kind: SshTerminalLineKind,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Thread-safe (caller-synchronized) bounded VT100/ANSI terminal line buffer.
 * - Incrementally decodes UTF-8 across arbitrary network chunk boundaries.
 * - Strips ANSI CSI/OSC/ESC control sequences across chunk boundaries.
 * - Handles \r\n, standalone \r (progress bar overwrite), and \b (backspace).
 * - Bounds total lines and per-line length to keep Compose rendering at 60fps.
 */
class SshTerminalBuffer(
    private val maxLines: Int = 500,
    private val maxLineLength: Int = 2000
) {
    private enum class EscState {
        NORMAL,
        ESC,
        CSI,
        OSC,
        OSC_ESC,
        STRING_TERM,
        STRING_TERM_ESC,
        CHARSET_SELECT
    }

    private val utf8Decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var leftoverBytes = ByteArray(0)

    private var escState = EscState.NORMAL
    private var pendingCarriageReturn = false

    private var nextLineId = 1L
    private val lines = ArrayList<SshTerminalLine>(128)
    private var activeLineId = nextLineId++
    private var activeLineKind = SshTerminalLineKind.STDOUT
    private val activeLine = StringBuilder(256)
    private var activeLineTimestamp = System.currentTimeMillis()

    fun appendBytes(bytes: ByteArray, length: Int, kind: SshTerminalLineKind = SshTerminalLineKind.STDOUT) {
        if (length <= 0) return
        val combined = if (leftoverBytes.isEmpty()) {
            ByteBuffer.wrap(bytes, 0, length)
        } else {
            val merged = ByteArray(leftoverBytes.size + length)
            System.arraycopy(leftoverBytes, 0, merged, 0, leftoverBytes.size)
            System.arraycopy(bytes, 0, merged, leftoverBytes.size, length)
            leftoverBytes = ByteArray(0)
            ByteBuffer.wrap(merged)
        }

        val charBuf = CharBuffer.allocate(combined.remaining() + 8)
        utf8Decoder.decode(combined, charBuf, false)
        if (combined.hasRemaining()) {
            val rem = ByteArray(combined.remaining())
            combined.get(rem)
            leftoverBytes = rem
        }
        charBuf.flip()
        if (charBuf.hasRemaining()) {
            appendDecodedText(charBuf.toString(), kind)
        }
    }

    fun appendSystemLine(text: String, kind: SshTerminalLineKind) {
        if (activeLine.isNotEmpty()) {
            commitActiveLine()
        }
        pendingCarriageReturn = false
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        normalized.split('\n').forEach { segment ->
            val clipped = if (segment.length > maxLineLength) {
                segment.take(maxLineLength) + "…"
            } else {
                segment
            }
            addCompletedLine(
                SshTerminalLine(
                    id = nextLineId++,
                    text = clipped,
                    kind = kind,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun appendDecodedText(text: String, kind: SshTerminalLineKind = SshTerminalLineKind.STDOUT) {
        if (text.isEmpty()) return
        if (activeLine.isEmpty()) {
            activeLineKind = kind
            activeLineTimestamp = System.currentTimeMillis()
        } else if (activeLineKind != kind && activeLineKind == SshTerminalLineKind.STDOUT) {
            // Keep active STDOUT line separate from STDERR if mixed
            commitActiveLine()
            activeLineKind = kind
            activeLineTimestamp = System.currentTimeMillis()
        }

        for (i in 0 until text.length) {
            val ch = text[i]
            when (escState) {
                EscState.NORMAL -> handleNormalChar(ch, kind)
                EscState.ESC -> handleEscChar(ch)
                EscState.CSI -> {
                    if (ch.code in 0x40..0x7E) {
                        escState = EscState.NORMAL
                    }
                }
                EscState.OSC -> {
                    when (ch) {
                        '\u0007' -> escState = EscState.NORMAL
                        '\u001B' -> escState = EscState.OSC_ESC
                    }
                }
                EscState.OSC_ESC -> {
                    escState = if (ch == '\\') EscState.NORMAL else EscState.OSC
                }
                EscState.STRING_TERM -> {
                    if (ch == '\u001B') escState = EscState.STRING_TERM_ESC
                }
                EscState.STRING_TERM_ESC -> {
                    escState = if (ch == '\\') EscState.NORMAL else EscState.STRING_TERM
                }
                EscState.CHARSET_SELECT -> {
                    escState = EscState.NORMAL
                }
            }
        }
    }

    private fun handleNormalChar(ch: Char, kind: SshTerminalLineKind) {
        when (ch) {
            '\u001B' -> {
                escState = EscState.ESC
            }
            '\n' -> {
                pendingCarriageReturn = false
                commitActiveLine()
                activeLineKind = kind
                activeLineTimestamp = System.currentTimeMillis()
            }
            '\r' -> {
                pendingCarriageReturn = true
            }
            '\b', '\u007F' -> {
                pendingCarriageReturn = false
                if (activeLine.isNotEmpty()) {
                    activeLine.deleteCharAt(activeLine.length - 1)
                }
            }
            '\t' -> {
                if (pendingCarriageReturn) {
                    activeLine.clear()
                    pendingCarriageReturn = false
                }
                appendBounded("    ")
            }
            '\u0007' -> Unit // Ignore BEL
            else -> {
                if (ch.code < 0x20) return
                if (pendingCarriageReturn) {
                    activeLine.clear()
                    pendingCarriageReturn = false
                }
                if (activeLine.length < maxLineLength) {
                    activeLine.append(ch)
                }
            }
        }
    }

    private fun handleEscChar(ch: Char) {
        escState = when (ch) {
            '[' -> EscState.CSI
            ']' -> EscState.OSC
            'P', '^', '_' -> EscState.STRING_TERM
            '(', ')', '*', '+' -> EscState.CHARSET_SELECT
            else -> EscState.NORMAL
        }
    }

    private fun appendBounded(str: String) {
        val remaining = maxLineLength - activeLine.length
        if (remaining > 0) {
            activeLine.append(if (str.length <= remaining) str else str.substring(0, remaining))
        }
    }

    private fun commitActiveLine() {
        val text = activeLine.toString()
        activeLine.clear()
        addCompletedLine(
            SshTerminalLine(
                id = activeLineId,
                text = text,
                kind = activeLineKind,
                timestamp = activeLineTimestamp
            )
        )
        activeLineId = nextLineId++
        activeLineTimestamp = System.currentTimeMillis()
    }

    private fun addCompletedLine(line: SshTerminalLine) {
        lines.add(line)
        while (lines.size > maxLines) {
            lines.removeAt(0)
        }
    }

    fun clear() {
        leftoverBytes = ByteArray(0)
        utf8Decoder.reset()
        escState = EscState.NORMAL
        pendingCarriageReturn = false
        lines.clear()
        activeLine.clear()
        activeLineId = nextLineId++
        activeLineKind = SshTerminalLineKind.STDOUT
        activeLineTimestamp = System.currentTimeMillis()
    }

    fun snapshot(): List<SshTerminalLine> {
        val out = ArrayList<SshTerminalLine>(lines.size + 1)
        out.addAll(lines)
        if (activeLine.isNotEmpty()) {
            out.add(
                SshTerminalLine(
                    id = activeLineId,
                    text = activeLine.toString(),
                    kind = activeLineKind,
                    timestamp = activeLineTimestamp
                )
            )
        }
        return out
    }

    fun detectPromptState(): SshPromptState {
        val candidate = activeLine.toString().trimEnd()
            .ifBlank { lines.lastOrNull { it.kind == SshTerminalLineKind.STDOUT || it.kind == SshTerminalLineKind.STDERR }?.text?.trimEnd().orEmpty() }
        return SshPromptDetector.detect(candidate)
    }
}

object SshPromptDetector {
    private val passwordPromptRegexes = listOf(
        Regex("""\[sudo\]\s*password.*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""(?:^|[\s:])(?:sudo\s+|root(?:'s)?\s+)?password(?:\s+for\s+[^:\n]+)?\s*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""enter\s+(?:new\s+|current\s+|old\s+)?(?:unix\s+|login\s+)?password\s*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""(?:retype|confirm)\s+(?:new\s+)?password\s*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""enter\s+passphrase(?:\s+for\s+[^:\n]+)?\s*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""passphrase\s*:\s*$""", RegexOption.IGNORE_CASE),
        Regex("""رمز(?:\s+عبور)?\s*:\s*$""")
    )

    private val confirmationPromptRegexes = listOf(
        Regex("""\[[yYnN]/[yYnN]\]\s*:?\s*$"""),
        Regex("""\((?:yes|no)/(?:yes|no)\)\s*[?:]*\s*$""", RegexOption.IGNORE_CASE),
        Regex("""do you want to continue\s*\?\s*.*$""", RegexOption.IGNORE_CASE),
        Regex("""are you sure.*\?\s*(?:\([^)]+\))?\s*$""", RegexOption.IGNORE_CASE),
        Regex("""press\s+(?:enter|return)\s+to\s+continue.*$""", RegexOption.IGNORE_CASE)
    )

    fun detect(rawLine: String): SshPromptState {
        val line = rawLine.trim()
        if (line.isEmpty()) return SshPromptState()
        // Normal shell prompts like "user@host:~$ " or "root@host:/etc# " are NOT password/confirm prompts
        if (line.endsWith("$") || line.endsWith("#") || line.endsWith(">")) {
            return SshPromptState()
        }
        if (passwordPromptRegexes.any { it.containsMatchIn(line) }) {
            return SshPromptState(kind = SshPromptKind.PASSWORD, promptLine = line)
        }
        if (confirmationPromptRegexes.any { it.containsMatchIn(line) }) {
            return SshPromptState(kind = SshPromptKind.CONFIRMATION, promptLine = line)
        }
        return SshPromptState()
    }
}
