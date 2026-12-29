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


def parse_java_template_constant(source: str, name: str):
    declaration = re.search(r"\bString\s+" + re.escape(name) + r"\s*=", source)
    if not declaration:
        raise ValueError("Java string constant not found: " + name)
    cursor = declaration.end()
    pieces = []
    while cursor < len(source):
        while cursor < len(source) and source[cursor].isspace():
            cursor += 1
        if cursor < len(source) and source[cursor] == '"':
            value, cursor = read_java_string(source, cursor)
            pieces.append(("text", value))
        else:
            expression = re.match(
                r"[A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)*",
                source[cursor:],
            )
            if not expression:
                raise ValueError("Unsupported Java expression in constant: " + name)
            value = expression.group(0)
            if not value.startswith("WebIcons.") or not re.fullmatch(r"WebIcons\.[A-Z0-9_]+", value):
                raise ValueError("Only WebIcons constants are allowed in HTML template: " + value)
            pieces.append(("expr", value))
            cursor += len(value)

        while cursor < len(source) and source[cursor].isspace():
            cursor += 1
        if cursor < len(source) and source[cursor] == "+":
            cursor += 1
            continue
        if cursor < len(source) and source[cursor] == ";":
            return pieces, declaration.end(), cursor
        raise ValueError("Unexpected expression terminator in Java constant: " + name)
    raise ValueError("Unterminated Java string constant: " + name)


def parse_java_constant(source: str, name: str):
    pieces, start, end = parse_java_template_constant(source, name)
    if any(kind != "text" for kind, _ in pieces):
        raise ValueError("Java constant contains non-literal terms: " + name)
    return "".join(value for _, value in pieces), start, end


def java_literal_expression(value: str, indent: str):
    chunks = [value[index:index + 112] for index in range(0, len(value), 112)] or [""]
    terms = [json.dumps(chunk, ensure_ascii=False) for chunk in chunks]
    expression = "\n" + indent + terms[0]
    for term in terms[1:]:
        expression += "\n" + indent + "    + " + term
    return expression


def replace_java_constant(source: str, name: str, value: str):
    _, expression_start, expression_end = parse_java_constant(source, name)
    line_start = source.rfind("\n", 0, expression_start) + 1
    indent = re.match(r"\s*", source[line_start:expression_start]).group(0) + "  "
    expression = java_literal_expression(value, indent)
    return source[:expression_start] + expression + source[expression_end:], len(value)


def replace_java_template_constant(source: str, name: str, pieces):
    _, expression_start, expression_end = parse_java_template_constant(source, name)
    line_start = source.rfind("\n", 0, expression_start) + 1
    indent = re.match(r"\s*", source[line_start:expression_start]).group(0) + "  "
    terms = []
    text_length = 0
    for kind, value in pieces:
        if kind == "text":
            text_length += len(value)
            if value:
                chunks = [value[index:index + 112] for index in range(0, len(value), 112)]
                terms.extend(json.dumps(chunk, ensure_ascii=False) for chunk in chunks)
        else:
            terms.append(value)
    if not terms:
        terms.append('""')
    expression = "\n" + indent + terms[0]
    for term in terms[1:]:
        expression += "\n" + indent + "    + " + term
    updated = source[:expression_start] + expression + source[expression_end:]
    return updated, text_length


def run_command(command):
    try:
        subprocess.run(command, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    except subprocess.CalledProcessError as error:
        details = (error.stderr or error.stdout or str(error)).strip()
        raise RuntimeError("Command failed: " + " ".join(command) + "\n" + details) from error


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
        return output_file.read_text(encoding="utf-8")


def make_template_fragment(pieces, expressions, marker_index):
    output = []
    for kind, value in pieces:
        if kind == "text":
            output.append(value)
        else:
            key = "E" + str(marker_index[0]).zfill(3)
            marker_index[0] += 1
            expressions[key] = value
            output.append(
                '<webui-java-expression-marker data-key="' + key
                + '"></webui-java-expression-marker>'
            )
    return "".join(output)


def restore_template_fragment(minified: str, expressions):
    pattern = re.compile(
        r'<webui-java-expression-marker\b[^>]*\bdata-key="(E[0-9]{3})"[^>]*>'
        r'</webui-java-expression-marker>'
    )
    pieces = []
    cursor = 0
    seen = []
    for match in pattern.finditer(minified):
        if match.start() > cursor:
            pieces.append(("text", minified[cursor:match.start()]))
        key = match.group(1)
        if key not in expressions:
            raise ValueError("HTML minifier produced an unknown Java expression marker: " + key)
        pieces.append(("expr", expressions[key]))
        seen.append(key)
        cursor = match.end()
    if cursor < len(minified):
        pieces.append(("text", minified[cursor:]))
    if len(seen) != len(set(seen)):
        raise ValueError("HTML minifier duplicated an embedded WebIcons expression.")
    return pieces, seen


def minify_embedded_web_ui(java_css_path: Path, java_html_path: Path):
    css_source = java_css_path.read_text(encoding="utf-8")
    html_source = java_html_path.read_text(encoding="utf-8")
    css, _, _ = parse_java_constant(css_source, "CSS")
    error_css, _, _ = parse_java_constant(css_source, "ERROR_404_CSS")
    head_pieces, _, _ = parse_java_template_constant(html_source, "FRAG_HEAD")
    top_pieces, _, _ = parse_java_template_constant(html_source, "FRAG_TOP")
    bottom_pieces, _, _ = parse_java_template_constant(html_source, "FRAG_BOTTOM")

    head = "".join(value for kind, value in head_pieces if kind == "text")
    if "<style>" not in head:
        raise ValueError("Web UI HTML head no longer contains the expected style insertion point.")

    expressions = {}
    marker_index = [0]
    marked_head = make_template_fragment(head_pieces, expressions, marker_index)
    marked_top = make_template_fragment(top_pieces, expressions, marker_index)
    marked_bottom = make_template_fragment(bottom_pieces, expressions, marker_index)
    marker_style = '<style id="__WEBUI_MINIFY_CSS__">'
    marked_head = marked_head.replace("<style>", marker_style, 1)
    dynamic_marker = "<webui-dynamic-insertion-marker></webui-dynamic-insertion-marker>"
    complete_template = marked_head + css + marked_top + dynamic_marker + marked_bottom + "</body></html>"
    minified_template = minify_text(complete_template, "html")

    if minified_template.count(dynamic_marker) != 1:
        raise ValueError("HTML minifier did not preserve the dynamic insertion marker.")
    before_dynamic, after_dynamic = minified_template.split(dynamic_marker, 1)

    style_match = re.search(
        r'(<style id="__WEBUI_MINIFY_CSS__">)(.*?)</style>',
        before_dynamic,
        flags=re.DOTALL,
    )
    if not style_match:
        raise ValueError("Could not recover minified CSS from the full HTML template.")
    minified_css = style_match.group(2)
    minified_head = before_dynamic[:style_match.start(2)].replace(marker_style, "<style>", 1)
    minified_top = before_dynamic[style_match.end(2):]

    closing_document = "</body></html>"
    if not after_dynamic.endswith(closing_document):
        raise ValueError("Minified HTML template lost its closing document tags.")
    minified_bottom = after_dynamic[:-len(closing_document)]

    if not minified_head.endswith("<style>") or not minified_top.startswith("</style>"):
        raise ValueError("HTML minifier changed the Web UI style-fragment boundaries.")

    minified_top_pieces, top_seen = restore_template_fragment(minified_top, expressions)
    minified_bottom_pieces, bottom_seen = restore_template_fragment(minified_bottom, expressions)
    all_seen = top_seen + bottom_seen
    if len(all_seen) != len(expressions) or set(all_seen) != set(expressions):
        raise ValueError("HTML minifier did not preserve all embedded WebIcons expressions.")
    new_css_source, css_length = replace_java_constant(css_source, "CSS", minified_css)
    new_css_source, error_css_length = replace_java_constant(
        new_css_source, "ERROR_404_CSS", minify_text(error_css, "css")
    )
    new_html_source, head_length = replace_java_constant(html_source, "FRAG_HEAD", minified_head)
    new_html_source, top_length = replace_java_template_constant(
        new_html_source, "FRAG_TOP", minified_top_pieces
    )
    new_html_source, bottom_length = replace_java_template_constant(
        new_html_source, "FRAG_BOTTOM", minified_bottom_pieces
    )

    java_css_path.write_text(new_css_source, encoding="utf-8")
    java_html_path.write_text(new_html_source, encoding="utf-8")
    return {
        "WebUiCss.CSS": (len(css), css_length),
        "WebUiCss.ERROR_404_CSS": (len(error_css), error_css_length),
        "WebUiHtml.FRAG_HEAD": (
            sum(len(value) for kind, value in head_pieces if kind == "text"),
            head_length,
        ),
        "WebUiHtml.FRAG_TOP": (
            sum(len(value) for kind, value in top_pieces if kind == "text"),
            top_length,
        ),
        "WebUiHtml.FRAG_BOTTOM": (
            sum(len(value) for kind, value in bottom_pieces if kind == "text"),
            bottom_length,
        ),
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
        report.write("\n".join(details) + "\n")
    for line in details:
        print(line)


if __name__ == "__main__":
    main()
