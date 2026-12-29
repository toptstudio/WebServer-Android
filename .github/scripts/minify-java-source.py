#!/usr/bin/env python3
"""Compact Java source without changing tokens, literals, line mapping, or required comments."""
from __future__ import annotations

import argparse
import os
import re
import tempfile
from pathlib import Path

JAVA_UNICODE_ESCAPE = re.compile(r"\\u+([0-9a-fA-F]{4})")
UNSAFE_UNICODE_LITERAL_CHARACTERS = {'"', "'", "\\\\", "\\n", "\\r"}
MERGING_PAIRS = {
    "++", "--", "//", "/*", "*/", "..", "->", "::", "==", "!=", "<=", ">=",
    "&&", "||", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=",
    "<<", ">>", ">>>", "...",
}


def is_word_char(char: str) -> bool:
    return char.isalnum() or char in "_$" or ord(char) > 127


def needs_separator(previous: str, current: str) -> bool:
    if not previous or not current:
        return False
    if is_word_char(previous) and is_word_char(current):
        return True
    if previous.isdigit() and current == ".":
        return True
    if previous == "." and current.isdigit():
        return True
    return previous + current in MERGING_PAIRS


def comment_end(source: str, start: int, line_comment: bool) -> int:
    if line_comment:
        end = source.find("\n", start + 2)
        return len(source) if end < 0 else end
    end = source.find("*/", start + 2)
    if end < 0:
        raise ValueError("Unterminated Java block comment")
    return end + 2


def literal_end(source: str, start: int, delimiter: str) -> int:
    if delimiter == '"""':
        cursor = start + 3
        while cursor < len(source):
            if source.startswith('"""', cursor):
                backslashes = 0
                index = cursor - 1
                while index >= start + 3 and source[index] == "\\":
                    backslashes += 1
                    index -= 1
                if backslashes % 2 == 0:
                    return cursor + 3
            cursor += 1
        raise ValueError("Unterminated Java text block")
    cursor = start + 1
    while cursor < len(source):
        char = source[cursor]
        if char == "\\":
            cursor += 2
            continue
        if char == delimiter:
            return cursor + 1
        if char == "\n":
            raise ValueError("Unterminated Java string or character literal")
        cursor += 1
    raise ValueError("Unterminated Java string or character literal")


def validate_unicode_escape_safety(source: str) -> None:
    """Reject escapes that can alter Java tokenization; preserve safe literal escapes."""
    cursor = 0
    while cursor < len(source):
        char = source[cursor]
        next_char = source[cursor + 1] if cursor + 1 < len(source) else ""

        if char == "/" and next_char in ("/", "*"):
            end = comment_end(source, cursor, next_char == "/")
            if JAVA_UNICODE_ESCAPE.search(source[cursor:end]):
                raise ValueError("Unicode escapes inside comments can alter Java pre-lexing")
            cursor = end
            continue

        if char == '"':
            delimiter = '"""' if source.startswith('"""', cursor) else '"'
            end = literal_end(source, cursor, delimiter)
            token = source[cursor:end]
            for match in JAVA_UNICODE_ESCAPE.finditer(token):
                translated = chr(int(match.group(1), 16))
                if translated in UNSAFE_UNICODE_LITERAL_CHARACTERS:
                    raise ValueError("Unicode escape in a literal can alter token boundaries")
            cursor = end
            continue

        if char == "'":
            end = literal_end(source, cursor, "'")
            token = source[cursor:end]
            for match in JAVA_UNICODE_ESCAPE.finditer(token):
                translated = chr(int(match.group(1), 16))
                if translated in UNSAFE_UNICODE_LITERAL_CHARACTERS:
                    raise ValueError("Unicode escape in a literal can alter token boundaries")
            cursor = end
            continue

        if JAVA_UNICODE_ESCAPE.match(source, cursor):
            raise ValueError("Unicode escapes outside literals can alter Java pre-lexing")
        cursor += 1


def compact_java(source: str) -> str:
    validate_unicode_escape_safety(source)

    output: list[str] = []
    cursor = 0
    previous = ""
    pending_space = False
    pending_newlines = 0

    def flush_space(next_char: str) -> None:
        nonlocal pending_space, pending_newlines
        if pending_newlines:
            output.append("\n" * pending_newlines)
            pending_newlines = 0
            pending_space = False
        elif pending_space:
            if needs_separator(previous, next_char):
                output.append(" ")
            pending_space = False

    while cursor < len(source):
        char = source[cursor]
        next_char = source[cursor + 1] if cursor + 1 < len(source) else ""

        if char in " \t\f\r\n":
            if char == "\n":
                pending_newlines += 1
            elif char == "\r" and next_char == "\n":
                pass
            else:
                pending_space = True
            cursor += 1
            continue

        if char == "/" and next_char in ("/", "*"):
            is_line = next_char == "/"
            end = comment_end(source, cursor, is_line)
            comment = source[cursor:end]
            flush_space("/")
            output.append(comment)
            previous = comment[-1:] or previous
            pending_space = True
            cursor = end
            continue

        if char == '"':
            delimiter = '"""' if source.startswith('"""', cursor) else '"'
            end = literal_end(source, cursor, delimiter)
            flush_space('"')
            token = source[cursor:end]
            output.append(token)
            previous = token[-1:]
            cursor = end
            continue

        if char == "'":
            end = literal_end(source, cursor, "'")
            flush_space("'")
            token = source[cursor:end]
            output.append(token)
            previous = token[-1:]
            cursor = end
            continue

        flush_space(char)
        output.append(char)
        previous = char
        cursor += 1

    if pending_newlines:
        output.append("\n" * pending_newlines)
    result = "".join(output)
    return result if result.endswith("\n") or not result else result + "\n"


def minify_roots(roots: list[Path]) -> tuple[int, int, int, list[str]]:
    files = 0
    before_total = 0
    after_total = 0
    skipped: list[str] = []
    for root in roots:
        if not root.exists():
            raise FileNotFoundError(f"Java source root does not exist: {root}")
        paths = [root] if root.is_file() else sorted(root.rglob("*.java"))
        for path in paths:
            if not path.is_file() or path.suffix != ".java":
                continue
            original = path.read_text(encoding="utf-8")
            try:
                compacted = compact_java(original)
            except ValueError as error:
                skipped.append(f"{path}: {error}")
                continue
            before = len(original.encode("utf-8"))
            after = len(compacted.encode("utf-8"))
            if after < before:
                descriptor, temporary = tempfile.mkstemp(
                    prefix=f".{path.name}.minify.", dir=str(path.parent)
                )
                try:
                    with os.fdopen(descriptor, "w", encoding="utf-8", newline="") as handle:
                        handle.write(compacted)
                    os.chmod(temporary, path.stat().st_mode)
                    os.replace(temporary, path)
                finally:
                    if os.path.exists(temporary):
                        os.unlink(temporary)
            files += 1
            before_total += before
            after_total += min(before, after)
    return files, before_total, after_total, skipped


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    files, before, after, skipped = minify_roots(args.roots)
    saved = before - after
    pct = 100.0 * saved / before if before else 0.0
    lines = [
        "# Java source compaction",
        "",
        f"Files scanned: {files}",
        f"Bytes before: {before}",
        f"Bytes after: {after}",
        f"Bytes saved: {saved} ({pct:.2f}%)",
        "",
        "All remaining source comments are retained after the separate AI-narration cleanup pass.",
        "Java string, character, and text-block contents are preserved byte-for-byte.",
        "Original newline positions are retained for compiler diagnostics.",
        "",
    ]
    if skipped:
        lines += ["## Files safely skipped", ""] + [f"- {item}" for item in skipped] + [""]
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(lines), encoding="utf-8")
    print(f"Compacted {files} Java files: {before} -> {after} bytes ({saved} bytes saved).")
    if skipped:
        print(f"Safely skipped {len(skipped)} file(s); see {args.report}.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
