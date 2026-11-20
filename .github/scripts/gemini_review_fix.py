#!/usr/bin/env python3
"""Analyze changed files and Gradle compile logs via Gemini API and emit verified fixes."""

import json
import os
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

GEMINI_MODEL = os.environ.get("GEMINI_MODEL", "gemini-3.8-flash")
API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()
COMPILE_EXIT_CODE = int(os.environ.get("COMPILE_EXIT_CODE", "0"))
COMPILE_LOG_PATH = Path(os.environ.get("COMPILE_LOG_PATH", "/tmp/gradle_compile.log"))
REPORT_PATH = Path(os.environ.get("REVIEW_REPORT_PATH", "/tmp/gemini_review_report.md"))

TEXT_EXTENSIONS = {
    ".kt", ".kts", ".java", ".xml", ".json", ".toml", ".properties", ".pro", ".md"
}
FORBIDDEN_PREFIXES = (".github/", "gradle/wrapper/")
FORBIDDEN_FILES = {"debug.keystore", "debug.keystore.base64", "local.properties"}
MAX_FILE_CHARS = 35000
MAX_TOTAL_CHARS = 160000


def run_git(args: list[str]) -> str:
    res = subprocess.run(["git", *args], capture_output=True, text=True, check=False)
    return res.stdout.strip()


def resolve_diff_range() -> str | None:
    event_name = os.environ.get("GITHUB_EVENT_NAME", "")
    base_ref = os.environ.get("GITHUB_BASE_REF", "")
    before_sha = os.environ.get("GITHUB_EVENT_BEFORE", "")

    if event_name == "pull_request" and base_ref:
        return f"origin/{base_ref}...HEAD"
    if before_sha and before_sha != "0" * 40:
        return f"{before_sha}..HEAD"
    has_parent = subprocess.run(
        ["git", "rev-parse", "--verify", "HEAD~1"],
        capture_output=True,
        check=False,
    ).returncode == 0
    return "HEAD~1..HEAD" if has_parent else None


def get_changed_files(diff_range: str | None) -> list[str]:
    if diff_range:
        out = run_git(["diff", "--name-only", "--diff-filter=ACMR", diff_range])
    else:
        out = run_git(["ls-files"])

    files = []
    for line in out.splitlines():
        rel = line.strip().replace("\\", "/")
        if not rel or rel in FORBIDDEN_FILES or rel.startswith(FORBIDDEN_PREFIXES):
            continue
        p = Path(rel)
        if p.is_file() and p.suffix.lower() in TEXT_EXTENSIONS:
            files.append(rel)
    return files


def read_compile_log() -> str:
    if not COMPILE_LOG_PATH.exists():
        return "(No compilation log captured)"
    text = COMPILE_LOG_PATH.read_text(encoding="utf-8", errors="replace")
    if len(text) > 16000:
        return "...(truncated)...\n" + text[-16000:]
    return text


def build_prompt(changed_files: list[str], diff_range: str | None, compile_log: str) -> str:
    diff_summary = run_git(["diff", "--stat", diff_range]) if (changed_files and diff_range) else ""
    sections = []
    total_chars = 0

    for rel in changed_files:
        content = Path(rel).read_text(encoding="utf-8", errors="replace")
        if len(content) > MAX_FILE_CHARS:
            content = content[:MAX_FILE_CHARS] + "\n... [TRUNCATED]"
        block = f"=== FILE: {rel} ===\n{content}\n"
        if total_chars + len(block) > MAX_TOTAL_CHARS:
            break
        sections.append(block)
        total_chars += len(block)

    files_blob = "\n".join(sections) if sections else "(No text source files changed)"

    return f"""You are a senior Android (Kotlin, Jetpack Compose, Gradle KTS, Room, Retrofit/Moshi) build and code review engineer.

Analyze the changed files and the Gradle build result below.
Identify ONLY real issues:
1. Compilation errors, unresolved references, missing imports, type mismatches, or KSP/Moshi/Room schema problems.
2. XML/JSON syntax errors, invalid manifest/resource names, or clear runtime/incompatibility bugs introduced in the changed files.
3. Do NOT rewrite working code for purely stylistic preferences.
4. NEVER modify `.github/`, signingConfigs, `applicationId`, or keystores.

Gradle compileDebugKotlin exit code: {COMPILE_EXIT_CODE}
Git diff summary:
{diff_summary}

Gradle Output:
```
{compile_log}
```

Changed File Contents:
{files_blob}

Return ONLY valid JSON matching this schema:
{{
  "has_issues": boolean,
  "summary_fa": "Short, clear Persian summary of findings or confirmation that no issues were found",
  "summary_en": "Short English summary",
  "fixes": [
    {{
      "path": "exact relative path from the changed files list",
      "reason": "why this fix is needed",
      "content": "complete corrected file content"
    }}
  ]
}}
If no fixes are needed, set "has_issues": false and "fixes": [].
"""


def call_gemini(prompt: str) -> dict:
    url = (
        f"https://generativelanguage.googleapis.com/v1beta/models/"
        f"{GEMINI_MODEL}:generateContent"
    )
    payload = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "temperature": 0.1,
            "responseMimeType": "application/json",
        },
    }
    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "x-goog-api-key": API_KEY,
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            raw = json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"Gemini API HTTP {exc.code}: {err_body}") from exc

    candidates = raw.get("candidates") or []
    if not candidates:
        raise RuntimeError(f"Empty Gemini response: {raw}")

    parts = candidates[0].get("content", {}).get("parts", [])
    text = "".join(part.get("text", "") for part in parts).strip()
    if text.startswith("```"):
        text = text.strip("`")
        if text.startswith("json"):
            text = text[4:].strip()
    return json.loads(text)


def is_safe_target(rel_path: str, allowed_root: Path) -> bool:
    norm = rel_path.strip().replace("\\", "/").lstrip("./")
    if not norm or norm in FORBIDDEN_FILES or norm.startswith(FORBIDDEN_PREFIXES):
        return False
    resolved = (allowed_root / norm).resolve()
    try:
        resolved.relative_to(allowed_root.resolve())
    except ValueError:
        return False
    return Path(norm).suffix.lower() in TEXT_EXTENSIONS


def main() -> int:
    if not API_KEY:
        print("GEMINI_API_KEY secret is not set; skipping AI review.")
        REPORT_PATH.write_text(
            "کلید `GEMINI_API_KEY` در GitHub Secrets تنظیم نشده است.\n",
            encoding="utf-8",
        )
        return 0

    diff_range = resolve_diff_range()
    changed_files = get_changed_files(diff_range)
    if not changed_files and COMPILE_EXIT_CODE == 0:
        print("No relevant changed text files and build succeeded.")
        REPORT_PATH.write_text(
            "فایل کد تغییریافته‌ای برای بررسی وجود نداشت و بیلد بدون خطا انجام شد.\n",
            encoding="utf-8",
        )
        return 0

    prompt = build_prompt(changed_files, diff_range, read_compile_log())
    result = call_gemini(prompt)

    has_issues = bool(result.get("has_issues"))
    summary_fa = str(result.get("summary_fa") or "").strip()
    summary_en = str(result.get("summary_en") or "").strip()
    fixes = result.get("fixes") or []

    repo_root = Path.cwd()
    applied: list[tuple[str, str]] = []
    if has_issues and isinstance(fixes, list):
        for fix in fixes:
            if not isinstance(fix, dict):
                continue
            rel_path = str(fix.get("path") or "").strip()
            new_content = fix.get("content")
            reason = str(fix.get("reason") or "").strip()
            if not isinstance(new_content, str) or not is_safe_target(rel_path, repo_root):
                print(f"Skipping unsafe or invalid fix path: {rel_path}")
                continue
            target = repo_root / rel_path
            old_content = target.read_text(encoding="utf-8", errors="replace") if target.exists() else ""
            if new_content != old_content:
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(new_content, encoding="utf-8")
                applied.append((rel_path, reason))
                print(f"Applied Gemini fix to: {rel_path}")

    report_lines = [
        "## گزارش بررسی خودکار Gemini AI",
        "",
        f"- **وضعیت کامپایل اولیه:** {'موفق ✅' if COMPILE_EXIT_CODE == 0 else f'دارای خطا ❌ (کد {COMPILE_EXIT_CODE})'}",
        f"- **فایل‌های بررسی‌شده:** {len(changed_files)}",
        f"- **اصلاحات اعمال‌شده:** {len(applied)}",
        "",
        "### خلاصه فارسی",
        summary_fa or "موردی ثبت نشد.",
        "",
        "### English Summary",
        summary_en or "No issues reported.",
    ]
    if applied:
        report_lines.extend(["", "### فایل‌های اصلاح‌شده"])
        for path, reason in applied:
            report_lines.append(f"- `{path}`: {reason}")

    REPORT_PATH.write_text("\n".join(report_lines) + "\n", encoding="utf-8")

    github_output = os.environ.get("GITHUB_OUTPUT")
    if github_output:
        with open(github_output, "a", encoding="utf-8") as fh:
            fh.write(f"fixes_applied={'true' if applied else 'false'}\n")
            fh.write(f"fixes_count={len(applied)}\n")

    return 0


if __name__ == "__main__":
    sys.exit(main())
