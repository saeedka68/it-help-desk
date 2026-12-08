package com.example

import com.example.data.network.SshPromptDetector
import com.example.data.network.SshPromptKind
import com.example.data.network.SshTerminalBuffer
import com.example.data.network.SshTerminalLineKind
import com.example.ui.RemoteUiState
import com.example.ui.SSH_CONSOLE_DEFAULT_HEIGHT_DP
import com.example.ui.SSH_CONSOLE_MAX_HEIGHT_DP
import com.example.ui.SSH_CONSOLE_MIN_HEIGHT_DP
import com.example.ui.SshConsoleWindowMode
import com.example.ui.clampSshConsoleHeightDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SshTerminalAndInteractiveTest {

    @Test
    fun `terminal buffer strips ANSI CSI and OSC sequences across split chunks`() {
        val buffer = SshTerminalBuffer(maxLines = 50, maxLineLength = 500)
        // Split ESC[01;32m and OSC title across multiple chunks
        val part1 = "\u001B]0;ubuntu@prod: ~\u0007\u001B[01;".toByteArray(Charsets.UTF_8)
        val part2 = "32mubuntu@prod\u001B[00m:\u001B[01;34m~\u001B[00m$ \r\n".toByteArray(Charsets.UTF_8)
        val part3 = "\u001B[?2004h[sudo] password for ubuntu: ".toByteArray(Charsets.UTF_8)

        buffer.appendBytes(part1, part1.size)
        buffer.appendBytes(part2, part2.size)
        buffer.appendBytes(part3, part3.size)

        val snap = buffer.snapshot()
        assertEquals(2, snap.size)
        assertEquals("ubuntu@prod:~$ ", snap[0].text)
        assertEquals("[sudo] password for ubuntu: ", snap[1].text)

        val prompt = buffer.detectPromptState()
        assertEquals(SshPromptKind.PASSWORD, prompt.kind)
        assertEquals("[sudo] password for ubuntu:", prompt.promptLine)
    }

    @Test
    fun `terminal buffer decodes split multi-byte UTF-8 Persian text without corruption`() {
        val buffer = SshTerminalBuffer()
        val full = "سلام سرور تست\n".toByteArray(Charsets.UTF_8)
        // Split right in the middle of a multi-byte UTF-8 character
        val splitIndex = 3
        val chunk1 = full.copyOfRange(0, splitIndex)
        val chunk2 = full.copyOfRange(splitIndex, full.size)

        buffer.appendBytes(chunk1, chunk1.size)
        buffer.appendBytes(chunk2, chunk2.size)

        val snap = buffer.snapshot()
        assertEquals(1, snap.size)
        assertEquals("سلام سرور تست", snap[0].text)
    }

    @Test
    fun `terminal buffer handles carriage return progress overwrite and backspace`() {
        val buffer = SshTerminalBuffer()
        val data = "Loading 10%\rLoading 50%\rLoading 100%\nTypoo\b!\n".toByteArray(Charsets.UTF_8)
        buffer.appendBytes(data, data.size)

        val snap = buffer.snapshot()
        assertEquals(2, snap.size)
        assertEquals("Loading 100%", snap[0].text)
        assertEquals("Typo!", snap[1].text)
    }

    @Test
    fun `terminal buffer enforces maxLines and maxLineLength bounds`() {
        val buffer = SshTerminalBuffer(maxLines = 5, maxLineLength = 12)
        for (i in 1..10) {
            buffer.appendSystemLine("line-$i-0123456789ABCDEF", SshTerminalLineKind.STDOUT)
        }
        val snap = buffer.snapshot()
        assertEquals(5, snap.size)
        assertTrue(snap.all { it.text.length <= 13 }) // 12 + ellipsis
        assertTrue(snap.last().text.startsWith("line-10"))
    }

    @Test
    fun `prompt detector distinguishes sudo password, confirmation, and normal shell prompts`() {
        assertEquals(SshPromptKind.PASSWORD, SshPromptDetector.detect("[sudo] password for root:").kind)
        assertEquals(SshPromptKind.PASSWORD, SshPromptDetector.detect("Password:").kind)
        assertEquals(SshPromptKind.PASSWORD, SshPromptDetector.detect("Enter passphrase for key '/root/.ssh/id_ed25519':").kind)

        assertEquals(SshPromptKind.CONFIRMATION, SshPromptDetector.detect("Do you want to continue? [Y/n]").kind)
        assertEquals(SshPromptKind.CONFIRMATION, SshPromptDetector.detect("Are you sure you want to continue connecting (yes/no)?").kind)
        assertEquals(SshPromptKind.CONFIRMATION, SshPromptDetector.detect("Press Enter to continue").kind)

        assertEquals(SshPromptKind.NONE, SshPromptDetector.detect("ubuntu@server:~$").kind)
        assertEquals(SshPromptKind.NONE, SshPromptDetector.detect("root@server:/etc#").kind)
        assertEquals(SshPromptKind.NONE, SshPromptDetector.detect("total 48").kind)
    }

    @Test
    fun `ssh console window height clamps within min and max bounds and defaults cleanly`() {
        assertEquals(SSH_CONSOLE_MIN_HEIGHT_DP, clampSshConsoleHeightDp(40f), 0.01f)
        assertEquals(SSH_CONSOLE_MIN_HEIGHT_DP, clampSshConsoleHeightDp(SSH_CONSOLE_MIN_HEIGHT_DP), 0.01f)
        assertEquals(320f, clampSshConsoleHeightDp(320f), 0.01f)
        assertEquals(SSH_CONSOLE_MAX_HEIGHT_DP, clampSshConsoleHeightDp(SSH_CONSOLE_MAX_HEIGHT_DP), 0.01f)
        assertEquals(SSH_CONSOLE_MAX_HEIGHT_DP, clampSshConsoleHeightDp(999f), 0.01f)

        val defaultState = RemoteUiState()
        assertEquals(SshConsoleWindowMode.STANDARD, defaultState.sshConsoleWindowMode)
        assertEquals(SSH_CONSOLE_DEFAULT_HEIGHT_DP, defaultState.sshConsoleHeightDp, 0.01f)
        assertEquals(3, SshConsoleWindowMode.entries.size)
    }
}
