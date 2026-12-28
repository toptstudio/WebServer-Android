#!/usr/bin/env python3
"""Remove only standalone, non-technical AI status comments."""
import argparse
import re
from pathlib import Path

EXTENSIONS = {".java", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".jsx", ".css", ".html", ".htm", ".xml", ".py", ".sh", ".bash", ".jsonc"}
STATUS = r"(?:added it|done it|updated this|fixed this section|changes made by (?:ai|chatgpt)|added this function|updated by (?:ai|chatgpt)|changes completed)"
PATTERNS = [
    re.compile(r"\s*//\s*" + STATUS + r"\s*", re.I),
    re.compile(r"\s*/\*\s*" + STATUS + r"\s*\*/\s*", re.I),
    re.compile(r"\s*<!--\s*" + STATUS + r"\s*-->\s*", re.I),
    re.compile(r"\s*#\s*" + STATUS + r"\s*", re.I),
]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--report", required=True, type=Path)
    args = parser.parse_args()
    removed = []
    for root in args.roots:
        if not root.exists():
            continue
        for path in ([root] if root.is_file() else root.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in EXTENSIONS:
                continue
            try:
                source = path.read_text(encoding="utf-8")
            except (OSError, UnicodeDecodeError):
                continue
            kept = []
            changed = False
            for number, line in enumerate(source.splitlines(keepends=True), 1):
                if any(pattern.fullmatch(line.rstrip("\r\n")) for pattern in PATTERNS):
                    removed.append(f"{path}:{number}")
                    changed = True
                else:
                    kept.append(line)
            if changed:
                path.write_text("".join(kept), encoding="utf-8")
    args.report.parent.mkdir(parents=True, exist_ok=True)
    details = "\n".join("- " + item for item in removed) if removed else "- No matching comments found."
    args.report.write_text("# AI status-comment cleanup\n\nRemoved: " + str(len(removed)) + "\n\n" + details + "\n", encoding="utf-8")
    print("Removed", len(removed), "meaningless AI status comment(s).")

if __name__ == "__main__":
    main()
