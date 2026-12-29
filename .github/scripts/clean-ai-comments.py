#!/usr/bin/env python3
"""Remove exact AI editing-status comments without touching technical comments or strings."""
import argparse
import re
from pathlib import Path

EXTENSIONS = {".java", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".jsx", ".css", ".html", ".htm", ".xml", ".py", ".sh", ".bash", ".jsonc"}
STATUS = re.compile(
    r"(?:added it|done it|updated this|fixed this section|changes made by (?:ai|chatgpt)|"
    r"added this function|updated by (?:ai|chatgpt)|changes completed)[.!]?",
    re.IGNORECASE,
)
LINE_COMMENT_EXTENSIONS = {
    ".java": ("//", "/*"),
    ".js": ("//", "/*"),
    ".mjs": ("//", "/*"),
    ".cjs": ("//", "/*"),
    ".ts": ("//", "/*"),
    ".tsx": ("//", "/*"),
    ".jsx": ("//", "/*"),
    ".css": ("/*",),
    ".py": ("#",),
    ".sh": ("#",),
    ".bash": ("#",),
    ".jsonc": ("//", "/*"),
}
HTML_COMMENT_EXTENSIONS = {".html", ".htm", ".xml"}


def find_comment(line: str, extension: str):
    """Find the first valid comment delimiter outside quoted strings."""
    if extension in HTML_COMMENT_EXTENSIONS:
        markers = ("<!--",)
    else:
        markers = LINE_COMMENT_EXTENSIONS.get(extension, ())

    quote = None
    escaped = False
    index = 0
    while index < len(line):
        if quote is not None:
            if escaped:
                escaped = False
            elif line[index] == "\\":
                escaped = True
            elif quote == '"""' and line.startswith('"""', index):
                quote = None
                index += 2
            elif quote != '"""' and line[index] == quote:
                quote = None
        else:
            if line.startswith('"""', index):
                quote = '"""'
                index += 2
            elif line[index] in ("'", '"') or line[index] == chr(96):
                quote = line[index]
            else:
                for marker in markers:
                    if line.startswith(marker, index):
                        return index, marker
        index += 1
    return None


def comment_text(line: str, start: int, marker: str):
    """Return the comment body only when it is a single-line comment."""
    tail = line[start + len(marker):].strip()
    if marker == "/*":
        if not tail.endswith("*/"):
            return None
        return tail[:-2].strip()
    if marker == "<!--":
        if not tail.endswith("-->"):
            return None
        return tail[:-3].strip()
    return tail


def clean_line(line: str, extension: str):
    """Remove a status-only comment, including an inline trailing comment."""
    body = line.rstrip("\r\n")
    newline = line[len(body):]
    match = find_comment(body, extension)
    if match is None:
        return line

    start, marker = match
    status = comment_text(body, start, marker)
    if status is None or not STATUS.fullmatch(status):
        return line

    code = body[:start]
    if not code.strip():
        return None
    return code.rstrip() + newline


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--report", required=True, type=Path)
    args = parser.parse_args()
    removed = []

    for root in args.roots:
        if not root.exists():
            continue
        paths = [root] if root.is_file() else root.rglob("*")
        for path in paths:
            if not path.is_file() or path.suffix.lower() not in EXTENSIONS:
                continue
            try:
                source = path.read_text(encoding="utf-8")
            except (OSError, UnicodeDecodeError):
                continue

            kept = []
            changed = False
            for number, line in enumerate(source.splitlines(keepends=True), 1):
                cleaned = clean_line(line, path.suffix.lower())
                if cleaned is None:
                    removed.append(f"{path}:{number}")
                    changed = True
                elif cleaned != line:
                    removed.append(f"{path}:{number} (inline status comment)")
                    kept.append(cleaned)
                    changed = True
                else:
                    kept.append(line)

            if changed:
                path.write_text("".join(kept), encoding="utf-8")

    args.report.parent.mkdir(parents=True, exist_ok=True)
    details = "\n".join("- " + item for item in removed) if removed else "- No matching comments found."
    args.report.write_text(
        "# AI status-comment cleanup\n\nRemoved: "
        + str(len(removed))
        + "\n\n"
        + details
        + "\n",
        encoding="utf-8",
    )
    print("Removed", len(removed), "meaningless AI status comment(s).")


if __name__ == "__main__":
    main()
