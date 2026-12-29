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
            return json.loads(source[start:cursor + 1]), cursor + 1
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
            if not re.fullmatch(r"WebIcons\.[A-Z0-9_]+", value):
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
    _, start, end = parse_java_constant(source, name)
    line_start = source.rfind("\n", 0, start) + 1
    indent = re.match(r"\s*", source[line_start:start]).group(0) + "  "
    return source[:start] + java_literal_expression(value, indent) + source[end:], len(value)

def replace_java_template_constant(source: str, name: str, pieces):
    _, start, end = parse_java_template_constant(source, name)
    line_start = source.rfind("\n", 0, start) + 1
    indent = re.match(r"\s*", source[line_start:start]).group(0) + "  "
    terms = []
    text_length = 0
    for kind, value in pieces:
        if kind == "text":
            text_length += len(value)
            terms.extend(
                json.dumps(value[index:index + 112], ensure_ascii=False)
                for index in range(0, len(value), 112)
            )
        else:
            terms.append(value)
    if not terms:
        terms.append('""')
    expression = "\n" + indent + terms[0]
    for term in terms[1:]:
        expression += "\n" + indent + "    + " + term
    return source[:start] + expression + source[end:], text_length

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
            command = ["npx", "--yes", "clean-css-cli@5.6.3", "-o", str(output_file), str(input_file)]
        else:
            command = [
                "npx", "--yes", "html-minifier-terser@7.2.0",
                "--collapse-whitespace", "--conservative-collapse",
                "--minify-js", "true", "--minify-css", "false",
                "--output", str(output_file), str(input_file),
            ]
        run_command(command)
        return output_file.read_text(encoding="utf-8")

def append_report(report_path: Path, heading: str, details):
    report_path.parent.mkdir(parents=True, exist_ok=True)
    with report_path.open("a", encoding="utf-8") as report:
        report.write("\n" + heading + "\n" + "\n".join(details) + "\n")

def minify_embedded_css(java_css_path: Path, report_path: Path):
    source = java_css_path.read_text(encoding="utf-8")
    css, _, _ = parse_java_constant(source, "CSS")
    error_css, _, _ = parse_java_constant(source, "ERROR_404_CSS")
    optimized_css = minify_text(css, "css")
    optimized_error_css = minify_text(error_css, "css")
    updated, main_size = replace_java_constant(source, "CSS", optimized_css)
    updated, error_size = replace_java_constant(updated, "ERROR_404_CSS", optimized_error_css)
    java_css_path.write_text(updated, encoding="utf-8")
    details = [
        f"- WebUiCss.CSS: {len(css)} -> {main_size} characters.",
        f"- WebUiCss.ERROR_404_CSS: {len(error_css)} -> {error_size} characters.",
    ]
    append_report(report_path, "## Embedded CSS minification", details)
    for detail in details:
        print(detail)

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
        r"""<webui-java-expression-marker\b[^>]*\bdata-key=(?:"(E[0-9]{3})"|'(E[0-9]{3})'|(E[0-9]{3}))[ \t]*/?>"""
        r"</webui-java-expression-marker>"
    )
    pieces = []
    cursor = 0
    seen = []
    for match in pattern.finditer(minified):
        if match.start() > cursor:
            pieces.append(("text", minified[cursor:match.start()]))
        key = next(group for group in match.groups() if group is not None)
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

def minify_embedded_html(java_html_path: Path, report_path: Path):
    source = java_html_path.read_text(encoding="utf-8")
    head_pieces, _, _ = parse_java_template_constant(source, "FRAG_HEAD")
    top_pieces, _, _ = parse_java_template_constant(source, "FRAG_TOP")
    bottom_pieces, _, _ = parse_java_template_constant(source, "FRAG_BOTTOM")
    if any(kind != "text" for kind, _ in head_pieces):
        raise ValueError("FRAG_HEAD must not contain dynamic Java expressions.")
    head = "".join(value for _, value in head_pieces)
    if "<style>" not in head:
        raise ValueError("FRAG_HEAD no longer contains the expected style insertion point.")

    expressions = {}
    marker_index = [0]
    marked_head = make_template_fragment(head_pieces, expressions, marker_index)
    marked_top = make_template_fragment(top_pieces, expressions, marker_index)
    marked_bottom = make_template_fragment(bottom_pieces, expressions, marker_index)
    css_marker = "__WEBUI_CSS_PAYLOAD_MARKER__"
    marked_head = marked_head.replace("<style>", "<style>" + css_marker, 1)
    dynamic_marker = "<webui-dynamic-insertion-marker></webui-dynamic-insertion-marker>"
    template = marked_head + marked_top + dynamic_marker + marked_bottom + "</body></html>"
    optimized = minify_text(template, "html")
    if optimized.count(dynamic_marker) != 1:
        raise ValueError("HTML minifier did not preserve the dynamic insertion marker.")
    before_dynamic, after_dynamic = optimized.split(dynamic_marker, 1)
    if before_dynamic.count(css_marker) != 1:
        raise ValueError("HTML minifier did not preserve the embedded CSS marker.")
    minified_head, minified_top = before_dynamic.split(css_marker, 1)
    closing_document = "</body></html>"
    if not after_dynamic.endswith(closing_document):
        raise ValueError("HTML minifier lost the closing document tags.")
    minified_bottom = after_dynamic[:-len(closing_document)]
    if not minified_head.endswith("<style>") or not minified_top.startswith("</style>"):
        raise ValueError("HTML minifier changed the Web UI style-fragment boundaries.")

    top_pieces, top_seen = restore_template_fragment(minified_top, expressions)
    bottom_pieces, bottom_seen = restore_template_fragment(minified_bottom, expressions)
    all_seen = top_seen + bottom_seen
    if len(all_seen) != len(expressions) or set(all_seen) != set(expressions):
        raise ValueError("HTML minifier did not preserve all embedded WebIcons expressions.")
    updated, head_size = replace_java_template_constant(source, "FRAG_HEAD", [("text", minified_head)])
    updated, top_size = replace_java_template_constant(updated, "FRAG_TOP", top_pieces)
    updated, bottom_size = replace_java_template_constant(updated, "FRAG_BOTTOM", bottom_pieces)
    java_html_path.write_text(updated, encoding="utf-8")
    details = [
        f"- WebUiHtml.FRAG_HEAD: {sum(len(v) for k, v in head_pieces if k == 'text')} -> {head_size} characters.",
        f"- WebUiHtml.FRAG_TOP: {sum(len(v) for k, v in top_pieces if k == 'text')} -> {top_size} characters.",
        f"- WebUiHtml.FRAG_BOTTOM: {sum(len(v) for k, v in bottom_pieces if k == 'text')} -> {bottom_size} characters.",
        f"- Embedded WebIcons expressions preserved: {len(expressions)}.",
    ]
    append_report(report_path, "## Embedded HTML minification", details)
    for detail in details:
        print(detail)

def minify_docs_html(html_root: Path, report_path: Path):
    details = []
    for path in sorted(html_root.rglob("*.html")):
        original = path.read_text(encoding="utf-8")
        optimized = minify_text(original, "html")
        if len(optimized) < len(original):
            path.write_text(optimized, encoding="utf-8")
            after = len(optimized)
        else:
            after = len(original)
        details.append(f"- {path}: {len(original)} -> {after} bytes.")
    append_report(report_path, "## Documentation HTML minification", details or ["- No HTML files found."])
    for detail in details:
        print(detail)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--phase", choices=("css", "html", "docs", "all"), default="all")
    parser.add_argument("--css-java", type=Path, required=True)
    parser.add_argument("--html-java", type=Path, required=True)
    parser.add_argument("--html-root", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    if args.phase in ("css", "all"):
        minify_embedded_css(args.css_java, args.report)
    if args.phase in ("html", "all"):
        minify_embedded_html(args.html_java, args.report)
    if args.phase in ("docs", "all"):
        minify_docs_html(args.html_root, args.report)

if __name__ == "__main__":
    main()
