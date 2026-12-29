#!/usr/bin/env python3
"""Minify Android XML resources and SVG assets without changing XML text content."""
from __future__ import annotations

import argparse
import os
import re
import sys
import tempfile
from pathlib import Path
from xml.dom import Node, minidom

XML_DECLARATION = re.compile(r"^<\?xml\s+[^?]*\?>", re.IGNORECASE | re.DOTALL)
XML_SPACE_URI = "http://www.w3.org/XML/1998/namespace"


def _remove_ignorable_whitespace(node: Node, inherited_preserve: bool = False) -> None:
    if node.nodeType == Node.DOCUMENT_NODE:
        for child in list(node.childNodes):
            if child.nodeType == Node.TEXT_NODE and child.data.isspace():
                node.removeChild(child)
            elif child.nodeType == Node.ELEMENT_NODE:
                _remove_ignorable_whitespace(child, False)
        return

    if node.nodeType != Node.ELEMENT_NODE:
        return

    space = node.getAttributeNS(XML_SPACE_URI, "space") or node.getAttribute("xml:space")
    preserve = inherited_preserve
    if space == "preserve":
        preserve = True
    elif space == "default":
        preserve = False

    children = list(node.childNodes)
    has_element_children = any(child.nodeType == Node.ELEMENT_NODE for child in children)
    has_mixed_text = any(
        child.nodeType == Node.CDATA_SECTION_NODE
        or (child.nodeType == Node.TEXT_NODE and bool(child.data.strip()))
        for child in children
    )

    if has_element_children and not has_mixed_text and not preserve:
        for child in children:
            if child.nodeType == Node.TEXT_NODE and child.data.isspace():
                node.removeChild(child)

    for child in list(node.childNodes):
        if child.nodeType == Node.ELEMENT_NODE:
            _remove_ignorable_whitespace(child, preserve)


def minify_xml(source: str) -> str:
    """Return a smaller, single-line XML document when whitespace is ignorable."""
    bom = "\ufeff" if source.startswith("\ufeff") else ""
    body = source[len(bom):]
    declaration_match = XML_DECLARATION.match(body)
    declaration = declaration_match.group(0) if declaration_match else ""

    if re.search(r"<!\s*DOCTYPE\b", body, re.IGNORECASE):
        raise ValueError("DOCTYPE declarations are not minified")

    document = minidom.parseString(body.encode("utf-8"))
    _remove_ignorable_whitespace(document)
    serialized = document.toxml()
    generated_declaration = XML_DECLARATION.match(serialized)
    if generated_declaration:
        serialized = serialized[generated_declaration.end():]

    candidate = bom + declaration + serialized
    if len(candidate.encode("utf-8")) >= len(source.encode("utf-8")):
        return source
    return candidate


def collect_files(roots: list[Path]) -> list[Path]:
    files: set[Path] = set()
    for root in roots:
        if not root.exists():
            raise FileNotFoundError(f"XML minification target does not exist: {root}")
        if root.is_file():
            if root.suffix.lower() in {".xml", ".svg"}:
                files.add(root)
            else:
                raise ValueError(f"Unsupported XML minification target: {root}")
        else:
            files.update(
                path for path in root.rglob("*")
                if path.is_file() and path.suffix.lower() in {".xml", ".svg"}
            )
    return sorted(files)


def _atomic_write(path: Path, content: str) -> None:
    temporary_path: str | None = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="w",
            encoding="utf-8",
            newline="",
            prefix=".xml-minify-",
            suffix=".tmp",
            dir=path.parent,
            delete=False,
        ) as temporary:
            temporary.write(content)
            temporary_path = temporary.name
        os.replace(temporary_path, path)
    finally:
        if temporary_path and os.path.exists(temporary_path):
            os.unlink(temporary_path)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "roots",
        nargs="*",
        type=Path,
        default=[Path("app/AndroidManifest.xml"), Path("app/res"), Path("docs/sitemap.xml")],
    )
    parser.add_argument("--check", action="store_true", help="fail if any target is not minified")
    parser.add_argument("--report", type=Path, help="append minification statistics to a Markdown report")
    args = parser.parse_args()

    try:
        files = collect_files(args.roots)
        changed = []
        unchanged = []
        total_before = 0
        total_after = 0

        for path in files:
            original = path.read_bytes().decode("utf-8")
            compacted = minify_xml(original)
            before = len(original.encode("utf-8"))
            after = len(compacted.encode("utf-8"))
            total_before += before
            total_after += after

            if compacted != original:
                if args.check:
                    print(f"XML is not minified: {path}", file=sys.stderr)
                    return 1
                _atomic_write(path, compacted)
                changed.append((path, before, after))
            else:
                unchanged.append(path)

        if args.report and not args.check:
            args.report.parent.mkdir(parents=True, exist_ok=True)
            with args.report.open("a", encoding="utf-8") as report:
                report.write("\n## XML and SVG resource minification\n\n")
                report.write(f"- Files inspected: {len(files)}\n")
                report.write(f"- Files compacted: {len(changed)}\n")
                report.write(f"- Files already compact: {len(unchanged)}\n")
                report.write(f"- Bytes saved: {total_before - total_after:,}\n")
                for path, before, after in changed:
                    report.write(f"- `{path.as_posix()}`: {before:,} -> {after:,} bytes\n")

        if args.check:
            print(f"XML/SVG validation passed for {len(files)} files.")
        else:
            print(
                f"XML/SVG minification processed {len(files)} files: "
                f"{len(changed)} compacted, {len(unchanged)} already compact, "
                f"{total_before - total_after:,} bytes saved."
            )
        return 0
    except Exception as error:
        print(f"XML/SVG minification failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
