#!/usr/bin/env python3
"""Compact Java source without changing tokens, literals, line mapping, or required comments."""
from __future__ import annotations

import argparse
import os
import re
import tempfile
from pathlib import Path

JAVA_UNICODE_ESCAPE = re.compile(r"\\u+([0-9a-fA-F]{4})")
UNSAFE_UNICODE_LITERAL_CHARACTERS = {'"', "'", "\\", "\n", "\r"}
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
        for index in range(start + 2, len(source)):
            if source[index] in "\r\n":
                return index
        return len(source)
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
    pending_newlines: list[str] = []

    def flush_space(next_char: str) -> None:
        nonlocal pending_space
        if pending_newlines:
            output.append("".join(pending_newlines))
            pending_newlines.clear()
            pending_space = False
        elif pending_space:
            if needs_separator(previous, next_char):
                output.append(" ")
            pending_space = False

    while cursor < len(source):
        char = source[cursor]
        next_char = source[cursor + 1] if cursor + 1 < len(source) else ""

        if char == "\r":
            if next_char == "\n":
                pending_newlines.append("\r\n")
                cursor += 2
            else:
                pending_newlines.append("\r")
                cursor += 1
            continue
        if char == "\n":
            pending_newlines.append("\n")
            cursor += 1
            continue
        if char in " \t\f":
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
        output.append("".join(pending_newlines))
    return "".join(output)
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


def minify_roots(
    roots: list[Path], *, write: bool = True
) -> tuple[int, int, int, list[str], list[str]]:
    entries: list[dict[str, object]] = []
    skipped: list[str] = []
    scanned = 0
    before_total = 0
    after_total = 0
    seen: set[Path] = set()

    for root in roots:
        if not root.exists():
            raise FileNotFoundError(f"Java source root does not exist: {root}")
        paths = [root] if root.is_file() else sorted(root.rglob("*.java"))
        for path in paths:
            if not path.is_file() or path.suffix != ".java":
                continue
            resolved = path.resolve()
            if resolved in seen:
                continue
            seen.add(resolved)
            scanned += 1
            raw = path.read_bytes()
            try:
                original = raw.decode("utf-8")
                compacted = compact_java(original)
                if compact_java(compacted) != compacted:
                    raise ValueError("Compaction was not idempotent")
            except (UnicodeError, ValueError) as error:
                skipped.append(f"{path}: {error}")
                entries.append({
                    "path": str(path),
                    "before": len(raw),
                    "candidate": None,
                    "saved": 0,
                    "status": f"skipped: {error}",
                    "content": None,
                })
                continue

            before = len(raw)
            candidate = len(compacted.encode("utf-8"))
            saved = max(0, before - candidate)
            entries.append({
                "path": str(path),
                "before": before,
                "candidate": candidate,
                "saved": saved,
                "status": "compacted" if saved else "unchanged",
                "content": compacted if saved else None,
                "mode": path.stat().st_mode & 0o7777,
                "original": raw,
            })
            before_total += before
            after_total += before - saved

    # All source files must pass before any one of them is modified.
    if skipped:
        for entry in entries:
            if entry["status"] in ("compacted", "unchanged"):
                entry["status"] = "not written: preflight failed"
        return scanned, before_total, after_total, skipped, [
            "| {path} | {before} | {candidate} | {saved} | {status} |".format(
                path=entry["path"],
                before=entry["before"],
                candidate=entry["candidate"] if entry["candidate"] is not None else "—",
                saved=entry["saved"],
                status=entry["status"],
            )
            for entry in entries
        ]

    if write:
        staged: list[tuple[str, Path, bytes, int]] = []
        replaced: list[tuple[Path, bytes, int]] = []
        try:
            for entry in entries:
                content = entry["content"]
                if content is None:
                    continue
                path = Path(str(entry["path"]))
                descriptor, temporary = tempfile.mkstemp(
                    prefix=f".{path.name}.minify.", dir=str(path.parent)
                )
                try:
                    with os.fdopen(descriptor, "wb") as handle:
                        handle.write(str(content).encode("utf-8"))
                        handle.flush()
                        os.fsync(handle.fileno())
                    os.chmod(temporary, int(entry["mode"]))
                except Exception:
                    if os.path.exists(temporary):
                        os.unlink(temporary)
                    raise
                staged.append((temporary, path, bytes(entry["original"]), int(entry["mode"])))

            for temporary, path, original, mode in staged:
                os.replace(temporary, path)
                replaced.append((path, original, mode))
        except Exception:
            # Roll back already-replaced files if publishing any staged file fails.
            for path, original, mode in reversed(replaced):
                descriptor, temporary = tempfile.mkstemp(
                    prefix=f".{path.name}.rollback.", dir=str(path.parent)
                )
                try:
                    with os.fdopen(descriptor, "wb") as handle:
                        handle.write(original)
                        handle.flush()
                        os.fsync(handle.fileno())
                    os.chmod(temporary, mode)
                    os.replace(temporary, path)
                finally:
                    if os.path.exists(temporary):
                        os.unlink(temporary)
            raise
        finally:
            for temporary, _, _, _ in staged:
                if os.path.exists(temporary):
                    os.unlink(temporary)

    details = [
        "| {path} | {before} | {candidate} | {saved} | {status} |".format(
            path=entry["path"],
            before=entry["before"],
            candidate=entry["candidate"],
            saved=entry["saved"],
            status=("check-only" if not write and entry["saved"] else entry["status"]),
        )
        for entry in entries
    ]
    return scanned, before_total, after_total, skipped, details


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--check", action="store_true", help="Report compaction results without modifying files.")
    args = parser.parse_args()
    files, before, after, skipped, details = minify_roots(args.roots, write=not args.check)
    saved = before - after
    pct = 100.0 * saved / before if before else 0.0
    lines = [
        "# Java source compaction",
        "",
        f"Files scanned: {files}",
        f"Bytes before: {before}",
        f"Bytes after: {after}",
        f"Bytes saved: {saved} ({pct:.2f}%)",
        f"Mode: {'check-only' if args.check else 'write'}",
        "",
        "Java literals and comments are preserved; original line terminators are retained.",
        "Every input passes lexical-safety and idempotence checks before files are written.",
        "",
        "## Per-file results",
        "",
        "| File | Bytes before | Candidate bytes | Bytes saved | Result |",
        "|---|---:|---:|---:|---|",
        *details,
        "",
    ]
    if skipped:
        lines += ["## Files safely skipped", ""] + [f"- {item}" for item in skipped] + [""]
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(lines), encoding="utf-8")
    print(f"Scanned {files} Java files: {before} -> {after} bytes ({saved} bytes saved).")
    if args.check:
        print("Check-only mode: no source files were modified.")
    if skipped:
        print(f"Refusing to modify any files because {len(skipped)} file(s) failed lexical-safety checks; see {args.report}.")
        return 1
    if files == 0:
        print("No Java source files were found.", file=__import__("sys").stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
