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

def minify_text(
    value: str,
    kind: str,
    *,
    minify_js: bool = True,
    minify_css: bool = True,
):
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
                "--minify-js", str(minify_js).lower(),
                "--minify-css", str(minify_css).lower(),
                "--output", str(output_file), str(input_file),
            ]
        run_command(command)
        return output_file.read_text(encoding="utf-8")

def normalize_html_eof(value: str) -> str:
    """Trim only whitespace after the final HTML token and retain one newline."""
    return value.rstrip(" \t\r\n") + "\n"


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
            output.append("<!--WEBUI_JAVA_EXPR_" + key + "-->")
    return "".join(output)

def restore_template_fragment(minified: str, expressions):
    pattern = re.compile(r"<!--WEBUI_JAVA_EXPR_(E[0-9]{3})-->")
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

def html_template_fragments(java_html_path: Path):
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
    css_marker = "/*!__WEBUI_CSS_PAYLOAD_MARKER__*/"
    marked_head = marked_head.replace("<style>", "<style>" + css_marker, 1)
    dynamic_marker = "<!--WEBUI_DYNAMIC_INSERTION_MARKER-->"
    template = marked_head + marked_top + dynamic_marker + marked_bottom + "</body></html>"
    return source, head_pieces, top_pieces, bottom_pieces, expressions, template, css_marker, dynamic_marker


def prepare_embedded_html(java_html_path: Path, staging_dir: Path):
    _, _, _, _, _, template, _, _ = html_template_fragments(java_html_path)
    staging_dir.mkdir(parents=True, exist_ok=True)
    input_path = staging_dir / ".webui-template-input.html"
    input_path.write_text(template, encoding="utf-8")
    print("Prepared complete Web UI HTML template for minification.")


def minify_embedded_html_js_input(staging_dir: Path):
    input_path = staging_dir / ".webui-template-input.html"
    output_path = staging_dir / ".webui-template-js-minified.html"
    if not input_path.is_file():
        raise FileNotFoundError("Prepared Web UI HTML template is missing.")
    output = minify_text(
        input_path.read_text(encoding="utf-8"),
        "html",
        minify_js=True,
        minify_css=False,
    )
    output_path.write_text(output, encoding="utf-8")
    print(f"Inline JavaScript minification produced {len(output)} characters.")


def minify_embedded_html_css_input(staging_dir: Path):
    input_path = staging_dir / ".webui-template-js-minified.html"
    output_path = staging_dir / ".webui-template-minified.html"
    if not input_path.is_file():
        raise FileNotFoundError("JavaScript-minified Web UI HTML template is missing.")
    output = minify_text(
        input_path.read_text(encoding="utf-8"),
        "html",
        minify_js=False,
        minify_css=True,
    )
    output_path.write_text(output, encoding="utf-8")
    print(f"Inline CSS minification produced {len(output)} characters.")


def minify_embedded_html_input(staging_dir: Path):
    minify_embedded_html_js_input(staging_dir)
    minify_embedded_html_css_input(staging_dir)


def verify_html_dynamic_marker(staging_dir: Path):
    output_path = staging_dir / ".webui-template-minified.html"
    if not output_path.is_file():
        raise FileNotFoundError("Minified Web UI HTML template is missing.")
    optimized = output_path.read_text(encoding="utf-8")
    dynamic_marker = "<!--WEBUI_DYNAMIC_INSERTION_MARKER-->"
    if optimized.count(dynamic_marker) != 1:
        raise ValueError("HTML minifier did not preserve the dynamic insertion marker.")
    before_dynamic, after_dynamic = optimized.split(dynamic_marker, 1)
    (staging_dir / ".webui-boundary-dynamic.json").write_text(
        json.dumps({"before": before_dynamic, "after": after_dynamic}), encoding="utf-8"
    )
    print("Dynamic HTML insertion marker preserved.")


def verify_html_css_marker(staging_dir: Path):
    boundary_path = staging_dir / ".webui-boundary-dynamic.json"
    if not boundary_path.is_file():
        raise FileNotFoundError("Dynamic HTML boundary check has not completed.")
    payload = json.loads(boundary_path.read_text(encoding="utf-8"))
    css_marker = "/*!__WEBUI_CSS_PAYLOAD_MARKER__*/"
    if payload["before"].count(css_marker) != 1:
        raise ValueError("HTML minifier did not preserve the embedded CSS marker.")
    head, top = payload["before"].split(css_marker, 1)
    (staging_dir / ".webui-boundary-css.json").write_text(
        json.dumps({"head": head, "top": top, "after": payload["after"]}),
        encoding="utf-8",
    )
    print("Embedded CSS marker preserved.")


def verify_html_closing_document(staging_dir: Path):
    boundary_path = staging_dir / ".webui-boundary-css.json"
    if not boundary_path.is_file():
        raise FileNotFoundError("Embedded CSS boundary check has not completed.")
    payload = json.loads(boundary_path.read_text(encoding="utf-8"))
    closing_document = "</body></html>"
    if not payload["after"].endswith(closing_document):
        raise ValueError("HTML minifier lost the closing document tags.")
    payload["bottom"] = payload["after"][:-len(closing_document)]
    del payload["after"]
    (staging_dir / ".webui-boundary-close.json").write_text(
        json.dumps(payload), encoding="utf-8"
    )
    print("Closing body and html tags preserved.")


def verify_html_style_opening(staging_dir: Path):
    boundary_path = staging_dir / ".webui-boundary-close.json"
    if not boundary_path.is_file():
        raise FileNotFoundError("Closing HTML boundary check has not completed.")
    payload = json.loads(boundary_path.read_text(encoding="utf-8"))
    if not payload["head"].endswith("<style>"):
        raise ValueError("HTML minifier changed the Web UI style opening boundary.")
    (staging_dir / ".webui-boundary-style-open.json").write_text(
        json.dumps(payload), encoding="utf-8"
    )
    print("Web UI style opening boundary preserved.")


def verify_html_style_closing(staging_dir: Path):
    boundary_path = staging_dir / ".webui-boundary-style-open.json"
    if not boundary_path.is_file():
        raise FileNotFoundError("Web UI style opening boundary check has not completed.")
    payload = json.loads(boundary_path.read_text(encoding="utf-8"))
    if not re.match(r"\s*</style>", payload["top"]):
        raise ValueError("HTML minifier changed the Web UI style closing boundary.")
    (staging_dir / ".webui-template-split.json").write_text(
        json.dumps(payload), encoding="utf-8"
    )
    print("Web UI style closing boundary preserved.")


def verify_html_style_boundaries(staging_dir: Path):
    verify_html_style_opening(staging_dir)
    verify_html_style_closing(staging_dir)


def split_embedded_html_minified(staging_dir: Path):
    verify_html_dynamic_marker(staging_dir)
    verify_html_css_marker(staging_dir)
    verify_html_closing_document(staging_dir)
    verify_html_style_boundaries(staging_dir)

def restore_embedded_html_icons(java_html_path: Path, staging_dir: Path):
    source, head_pieces, top_pieces, bottom_pieces, expressions, _, _, _ = (
        html_template_fragments(java_html_path)
    )
    split_path = staging_dir / ".webui-template-split.json"
    if not split_path.is_file():
        raise FileNotFoundError("Validated Web UI HTML fragments are missing.")
    split_payload = json.loads(split_path.read_text(encoding="utf-8"))
    minified_top_pieces, top_seen = restore_template_fragment(split_payload["top"], expressions)
    minified_bottom_pieces, bottom_seen = restore_template_fragment(
        split_payload["bottom"], expressions
    )
    all_seen = top_seen + bottom_seen
    if len(all_seen) != len(expressions) or set(all_seen) != set(expressions):
        raise ValueError("HTML minifier did not preserve all embedded WebIcons expressions.")
    restored_payload = {
        "source_sha256": __import__("hashlib").sha256(source.encode("utf-8")).hexdigest(),
        "head": split_payload["head"],
        "top": minified_top_pieces,
        "bottom": minified_bottom_pieces,
        "head_before": sum(len(value) for kind, value in head_pieces if kind == "text"),
        "top_before": sum(len(value) for kind, value in top_pieces if kind == "text"),
        "bottom_before": sum(len(value) for kind, value in bottom_pieces if kind == "text"),
        "icon_expressions": len(expressions),
    }
    (staging_dir / ".webui-template-restored.json").write_text(
        json.dumps(restored_payload), encoding="utf-8"
    )
    print(f"Restored {len(expressions)} WebIcons expressions.")


def write_restored_embedded_html(java_html_path: Path, staging_dir: Path, report_path: Path):
    import hashlib

    payload_path = staging_dir / ".webui-template-restored.json"
    if not payload_path.is_file():
        raise FileNotFoundError("Restored Web UI HTML payload is missing.")
    payload = json.loads(payload_path.read_text(encoding="utf-8"))
    source = java_html_path.read_text(encoding="utf-8")
    actual_hash = hashlib.sha256(source.encode("utf-8")).hexdigest()
    if actual_hash != payload["source_sha256"]:
        raise RuntimeError("WebUiHtml.java changed after the minified template was prepared.")

    updated, head_size = replace_java_template_constant(
        source, "FRAG_HEAD", [("text", payload["head"])]
    )
    updated, top_size = replace_java_template_constant(updated, "FRAG_TOP", payload["top"])
    updated, bottom_size = replace_java_template_constant(updated, "FRAG_BOTTOM", payload["bottom"])
    java_html_path.write_text(updated, encoding="utf-8")

    details = [
        f"- WebUiHtml.FRAG_HEAD: {payload['head_before']} -> {head_size} characters.",
        f"- WebUiHtml.FRAG_TOP: {payload['top_before']} -> {top_size} characters.",
        f"- WebUiHtml.FRAG_BOTTOM: {payload['bottom_before']} -> {bottom_size} characters.",
        f"- Embedded WebIcons expressions preserved: {payload['icon_expressions']}.",
    ]
    append_report(report_path, "## Embedded HTML minification", details)
    for detail in details:
        print(detail)

    for name in (
        ".webui-template-input.html",
        ".webui-template-js-minified.html",
        ".webui-template-minified.html",
        ".webui-template-split.json",
        ".webui-template-restored.json",
    ):
        (staging_dir / name).unlink(missing_ok=True)


def restore_embedded_html(java_html_path: Path, staging_dir: Path, report_path: Path):
    split_embedded_html_minified(staging_dir)
    restore_embedded_html_icons(java_html_path, staging_dir)
    write_restored_embedded_html(java_html_path, staging_dir, report_path)

def minify_embedded_html(java_html_path: Path, report_path: Path):
    staging_dir = report_path.parent
    prepare_embedded_html(java_html_path, staging_dir)
    minify_embedded_html_input(staging_dir)
    restore_embedded_html(java_html_path, staging_dir, report_path)

def minify_docs_html(html_root: Path, report_path: Path):
    """Minify complete published HTML pages, including their inline CSS and JavaScript."""
    details = []
    for path in sorted(html_root.rglob("*.html")):
        original = path.read_text(encoding="utf-8")
        with tempfile.TemporaryDirectory(prefix="docs-html-minify-") as temp:
            staging = Path(temp)
            input_path = staging / "input.html"
            output_path = staging / "output.html"
            input_path.write_text(original, encoding="utf-8")
            run_command([
                "npx",
                "--yes",
                "html-minifier-terser@7.2.0",
                "--collapse-whitespace",
                "--conservative-collapse",
                "--minify-css",
                "true",
                "--minify-js",
                "true",
                "--output",
                str(output_path),
                str(input_path),
            ])
            optimized = normalize_html_eof(output_path.read_text(encoding="utf-8"))

        if len(optimized) < len(original):
            path.write_text(optimized, encoding="utf-8")
            after = len(optimized)
            result = "HTML, inline CSS and inline JavaScript minified"
        else:
            after = len(original)
            result = "already compact; original retained"
        detail = f"- {path}: {len(original)} -> {after} bytes ({result})."
        details.append(detail)
    append_report(
        report_path,
        "## Complete HTML minification (html-minifier-terser 7.2.0; inline CSS and JavaScript enabled)",
        details or ["- No HTML files found."],
    )
    for detail in details:
        print(detail)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--phase",
        choices=("css", "html-prepare", "html-minify-js", "html-minify-css", "html-minify", "html-dynamic", "html-css-boundary", "html-closing-boundary", "html-style-opening", "html-style-closing", "html-style-boundary", "html-split", "html-icons", "html-write", "html-restore", "html", "docs", "all"),
        default="all",
    )
    parser.add_argument("--css-java", type=Path, required=True)
    parser.add_argument("--html-java", type=Path, required=True)
    parser.add_argument("--html-root", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    staging_dir = args.report.parent
    if args.phase in ("css", "all"):
        minify_embedded_css(args.css_java, args.report)
    if args.phase in ("html-prepare",):
        prepare_embedded_html(args.html_java, staging_dir)
    if args.phase == "html-minify-js":
        minify_embedded_html_js_input(staging_dir)
    if args.phase == "html-minify-css":
        minify_embedded_html_css_input(staging_dir)
    if args.phase == "html-minify":
        minify_embedded_html_input(staging_dir)
    if args.phase == "html-dynamic":
        verify_html_dynamic_marker(staging_dir)
    if args.phase == "html-css-boundary":
        verify_html_css_marker(staging_dir)
    if args.phase == "html-closing-boundary":
        verify_html_closing_document(staging_dir)
    if args.phase == "html-style-opening":
        verify_html_style_opening(staging_dir)
    if args.phase == "html-style-closing":
        verify_html_style_closing(staging_dir)
    if args.phase == "html-style-boundary":
        verify_html_style_boundaries(staging_dir)
    if args.phase == "html-split":
        split_embedded_html_minified(staging_dir)
    if args.phase == "html-icons":
        restore_embedded_html_icons(args.html_java, staging_dir)
    if args.phase == "html-write":
        write_restored_embedded_html(args.html_java, staging_dir, args.report)
    if args.phase == "html-restore":
        restore_embedded_html(args.html_java, staging_dir, args.report)
    if args.phase in ("html", "all"):
        minify_embedded_html(args.html_java, args.report)
    if args.phase in ("docs", "all"):
        minify_docs_html(args.html_root, args.report)

if __name__ == "__main__":
    main()
