#!/usr/bin/env python3
"""Minify CSS/HTML embedded in Java constants and complete HTML deployment files."""
import argparse
import json
import re
import subprocess
import tempfile
from pathlib import Path


def read_java_string(source: str, start: int):
    if source[start] != '"':
        raise ValueError("Expected a Java string literal.")
    cursor = start + 1
    escaped = False
    while cursor < len(source):
        char = source[cursor]
        if escaped:
            escaped = False
        elif char == "\\":
            escaped = True
        elif char == '"':
            literal = source[start:cursor + 1]
            return json.loads(literal), cursor + 1
        cursor += 1
    raise ValueError("Unterminated Java string literal.")


def parse_java_constant(source: str, name: str):
    declaration = re.search(r"\bString\s+" + re.escape(name) + r"\s*=", source)
    if not declaration:
        raise ValueError("Java string constant not found: " + name)
    cursor = declaration.end()
    pieces = []
    while cursor < len(source):
        while cursor < len(source) and source[cursor].isspace():
            cursor += 1
        if cursor >= len(source) or source[cursor] != '"':
            raise ValueError("Expected literal concatenation in constant: " + name)
        value, cursor = read_java_string(source, cursor)
        pieces.append(value)
        while cursor < len(source) and source[cursor].isspace():
            cursor += 1
        if cursor < len(source) and source[cursor] == "+":
            cursor += 1
            continue
        if cursor < len(source) and source[cursor] == ";":
            return "".join(pieces), declaration.end(), cursor
        raise ValueError("Unexpected expression in Java string constant: " + name)
    raise ValueError("Unterminated Java string constant: " + name)


def replace_java_constant(source: str, name: str, value: str):
    _, expression_start, expression_end = parse_java_constant(source, name)
    line_start = source.rfind("\n", 0, expression_start) + 1
    declaration_indent = re.match(r"\s*", source[line_start:expression_start]).group(0)
    indent = declaration_indent + "  "
    chunks = [value[index:index + 112] for index in range(0, len(value), 112)] or [""]
    expression = "\n" + indent + json.dumps(chunks[0], ensure_ascii=False)
    for chunk in chunks[1:]:
        expression += "\n" + indent + "    + " + json.dumps(chunk, ensure_ascii=False)
    return source[:expression_start] + expression + source[expression_end:], len(value)


def run_command(command):
    subprocess.run(command, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)


def minify_text(value: str, kind: str):
    with tempfile.TemporaryDirectory(prefix="source-minify-") as temp:
        root = Path(temp)
        input_file = root / ("input.css" if kind == "css" else "input.html")
        output_file = root / ("output.css" if kind == "css" else "output.html")
        input_file.write_text(value, encoding="utf-8")
        if kind == "css":
            command = [
                "npx", "--yes", "clean-css-cli@5.6.3",
                "-o", str(output_file), str(input_file),
            ]
        else:
            command = [
                "npx", "--yes", "html-minifier-terser@7.2.0",
                "--collapse-whitespace", "--conservative-collapse",
                "--minify-js", "true", "--minify-css", "true",
                "--output", str(output_file), str(input_file),
            ]
        run_command(command)
        result = output_file.read_text(encoding="utf-8")
        return result


def minify_embedded_web_ui(java_css_path: Path, java_html_path: Path):
    css_source = java_css_path.read_text(encoding="utf-8")
    html_source = java_html_path.read_text(encoding="utf-8")
    css, _, _ = parse_java_constant(css_source, "CSS")
    error_css, _, _ = parse_java_constant(css_source, "ERROR_404_CSS")
    head, _, _ = parse_java_constant(html_source, "FRAG_HEAD")
    top, _, _ = parse_java_constant(html_source, "FRAG_TOP")
    bottom, _, _ = parse_java_constant(html_source, "FRAG_BOTTOM")

    style_open = "<style>"
    if style_open not in head:
        raise ValueError("Web UI HTML head no longer contains the expected style insertion point.")
    marker_style = '<style id="__WEBUI_MINIFY_CSS__">'
    marked_head = head.replace(style_open, marker_style, 1)
    marker = "<webui-dynamic-insertion-marker></webui-dynamic-insertion-marker>"
    complete_template = marked_head + css + top + marker + bottom + "</body></html>"
    minified_template = minify_text(complete_template, "html")

    if minified_template.count(marker) != 1:
        raise ValueError("HTML minifier did not preserve the dynamic insertion marker.")
    before_dynamic, after_dynamic = minified_template.split(marker, 1)

    style_match = re.search(
        r'(<style id="__WEBUI_MINIFY_CSS__">)(.*?)</style>',
        before_dynamic,
        flags=re.DOTALL,
    )
    if not style_match:
        raise ValueError("Could not recover the minified CSS from the full HTML template.")
    minified_css = style_match.group(2)
    minified_head = before_dynamic[:style_match.start(2)].replace(marker_style, style_open, 1)
    minified_top = before_dynamic[style_match.end(2):]

    closing_document = "</body></html>"
    if not after_dynamic.endswith(closing_document):
        raise ValueError("Minified HTML template lost its closing document tags.")
    minified_bottom = after_dynamic[:-len(closing_document)]

    # The three Java fragments plus CSS must reconstruct the minified document exactly.
    if not minified_head.endswith(style_open) or not minified_top.startswith("</style>"):
        raise ValueError("HTML minifier changed the Web UI style-fragment boundaries.")

    new_css_source, css_length = replace_java_constant(css_source, "CSS", minified_css)
    new_css_source, error_css_length = replace_java_constant(new_css_source, "ERROR_404_CSS", minify_text(error_css, "css"))
    new_html_source, head_length = replace_java_constant(html_source, "FRAG_HEAD", minified_head)
    new_html_source, top_length = replace_java_constant(new_html_source, "FRAG_TOP", minified_top)
    new_html_source, bottom_length = replace_java_constant(new_html_source, "FRAG_BOTTOM", minified_bottom)

    java_css_path.write_text(new_css_source, encoding="utf-8")
    java_html_path.write_text(new_html_source, encoding="utf-8")
    return {
        "WebUiCss.CSS": (len(css), css_length),
        "WebUiCss.ERROR_404_CSS": (len(error_css), error_css_length),
        "WebUiHtml.FRAG_HEAD": (len(head), head_length),
        "WebUiHtml.FRAG_TOP": (len(top), top_length),
        "WebUiHtml.FRAG_BOTTOM": (len(bottom), bottom_length),
    }


def minify_html_file(path: Path):
    original = path.read_text(encoding="utf-8")
    result = minify_text(original, "html")
    if len(result) < len(original):
        path.write_text(result, encoding="utf-8")
        return len(original), len(result)
    return len(original), len(original)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--css-java", type=Path, required=True)
    parser.add_argument("--html-java", type=Path, required=True)
    parser.add_argument("--html-root", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()

    results = minify_embedded_web_ui(args.css_java, args.html_java)
    details = []
    for name, (before, after) in results.items():
        details.append(f"- {name}: {before} -> {after} characters.")
    for path in sorted(args.html_root.rglob("*.html")):
        before, after = minify_html_file(path)
        details.append(f"- {path}: {before} -> {after} bytes.")

    args.report.parent.mkdir(parents=True, exist_ok=True)
    with args.report.open("a", encoding="utf-8") as report:
        report.write("\n## Embedded CSS and HTML minification\n")
        report.write("\n".join(details) + "\n")
    for line in details:
        print(line)


if __name__ == "__main__":
    main()
