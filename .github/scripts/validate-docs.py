#!/usr/bin/env python3
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit
import json
import re
import sys


class PageParser(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.ids = []
        self.stylesheets = []
        self.scripts = []
        self.module_scripts = []
        self.inline_styles = 0
        self.inline_module_scripts = 0
        self.internal_links = []
        self.jsonld_scripts = []
        self._capturing_jsonld = False
        self._jsonld_chunks = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)

        if attrs.get("id"):
            self.ids.append(attrs["id"])

        if "style" in attrs:
            self.inline_styles += 1

        if tag == "style":
            self.inline_styles += 1

        if tag == "link" and "stylesheet" in (attrs.get("rel") or "").lower().split():
            if attrs.get("href"):
                self.stylesheets.append(attrs["href"])

        if tag == "script":
            script_type = (attrs.get("type") or "").lower()
            if attrs.get("src"):
                self.scripts.append(attrs["src"])
                if script_type == "module":
                    self.module_scripts.append(attrs["src"])
            elif script_type == "module":
                self.inline_module_scripts += 1

            self._capturing_jsonld = script_type == "application/ld+json"
            self._jsonld_chunks = []

    def handle_data(self, data):
        if self._capturing_jsonld:
            self._jsonld_chunks.append(data)

    def handle_endtag(self, tag):
        if tag == "script" and self._capturing_jsonld:
            self.jsonld_scripts.append("".join(self._jsonld_chunks))
            self._capturing_jsonld = False
            self._jsonld_chunks = []


def validate_css(path):
    source = path.read_text(encoding="utf-8")
    depth = 0
    state = "normal"
    index = 0

    while index < len(source):
        char = source[index]
        next_char = source[index + 1] if index + 1 < len(source) else ""

        if state == "comment":
            if char == "*" and next_char == "/":
                state = "normal"
                index += 2
                continue
        elif state in ("single", "double"):
            if char == "\\\\":
                index += 2
                continue
            if (state == "single" and char == "'") or (state == "double" and char == '"'):
                state = "normal"
        else:
            if char == "/" and next_char == "*":
                state = "comment"
                index += 2
                continue
            if char == "'":
                state = "single"
            elif char == '"':
                state = "double"
            elif char == "\\\\":
                index += 2
                continue
            elif char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                if depth < 0:
                    raise SystemExit(f"Unexpected closing brace in {path}")

        index += 1

    if depth != 0 or state != "normal":
        raise SystemExit(f"Unbalanced CSS syntax in {path}: depth={depth}, state={state}")


def validate_local_assets(parser, root, label):
    for asset in parser.stylesheets + parser.scripts:
        parsed = urlsplit(asset)
        if parsed.scheme or parsed.netloc or parsed.path.startswith("data:"):
            continue

        asset_path = parsed.path.lstrip("/")
        if asset_path.startswith("./"):
            asset_path = asset_path[2:]

        local_path = root / asset_path
        if not local_path.is_file():
            raise SystemExit(f"{label} references a missing asset: {asset}")


def require_single_asset(values, suffix, label):
    matches = [value for value in values if urlsplit(value).path.endswith(suffix)]
    if len(matches) != 1:
        raise SystemExit(f"{label} must reference {suffix} exactly once; found {len(matches)}.")


def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: validate-docs.py <site-root>")

    root = Path(sys.argv[1]).resolve()
    if not root.is_dir():
        raise SystemExit(f"Site root does not exist: {root}")

    index_path = root / "index.html"
    privacy_path = root / "privacy.html"
    app_js_path = root / "assets/js/app.js"
    app_css_path = root / "assets/css/app.css"
    runtime_path = root / "assets/js/site-runtime.js"
    privacy_css_path = root / "assets/css/privacy.css"
    service_worker_path = root / "sw.js"
    llms_path = root / "llms.txt"

    required = (
        index_path,
        privacy_path,
        app_js_path,
        app_css_path,
        runtime_path,
        privacy_css_path,
        service_worker_path,
        llms_path,
    )
    missing = [str(path.relative_to(root)) for path in required if not path.is_file() or not path.stat().st_size]
    if missing:
        raise SystemExit("Missing or empty website files: " + ", ".join(missing))

    index_parser = PageParser()
    index_parser.feed(index_path.read_text(encoding="utf-8"))
    index_parser.close()

    privacy_parser = PageParser()
    privacy_parser.feed(privacy_path.read_text(encoding="utf-8"))
    privacy_parser.close()

    if index_parser.inline_styles or privacy_parser.inline_styles:
        raise SystemExit("Website CSS must remain in external stylesheets.")
    if index_parser.inline_module_scripts:
        raise SystemExit("The main app module must remain an external script.")

    require_single_asset(index_parser.stylesheets, "assets/css/app.css", "Homepage")
    require_single_asset(privacy_parser.stylesheets, "assets/css/privacy.css", "Privacy page")
    require_single_asset(index_parser.module_scripts, "assets/js/app.js", "Homepage module")
    require_single_asset(index_parser.scripts, "assets/js/site-runtime.js", "Homepage runtime")

    validate_local_assets(index_parser, root, "Homepage")
    validate_local_assets(privacy_parser, root, "Privacy page")

    validate_css(app_css_path)
    validate_css(privacy_css_path)

    duplicate_ids = sorted({value for value in index_parser.ids if index_parser.ids.count(value) > 1})
    if duplicate_ids:
        raise SystemExit("Duplicate homepage IDs: " + ", ".join(duplicate_ids))

    missing_static_links = sorted(set(index_parser.internal_links) - set(index_parser.ids))
    if missing_static_links:
        raise SystemExit("Homepage links target missing static IDs: " + ", ".join(missing_static_links))

    for position, schema in enumerate(index_parser.jsonld_scripts, start=1):
        try:
            json.loads(schema)
        except json.JSONDecodeError as error:
            raise SystemExit(f"Invalid JSON-LD block {position}: {error}") from error

    if not index_parser.jsonld_scripts:
        raise SystemExit("Homepage JSON-LD structured data is missing.")

    app_js = app_js_path.read_text(encoding="utf-8")
    llms = llms_path.read_text(encoding="utf-8")
    anchors = set(re.findall(r"https://webserver[.]toptstudio[.]xyz/#([A-Za-z0-9_-]+)", llms))
    missing_anchors = []

    for anchor in sorted(anchors - set(index_parser.ids)):
        id_pattern = rf"""\bid\s*:\s*["']{re.escape(anchor)}["']"""
        target_pattern = rf"""\btarget\s*:\s*["']{re.escape(anchor)}["']"""
        if not re.search(id_pattern, app_js) and not re.search(target_pattern, app_js):
            missing_anchors.append(anchor)

    if missing_anchors:
        raise SystemExit("llms.txt anchors missing from HTML and app module: " + ", ".join(missing_anchors))

    print(
        f"Validated {root}: homepage/privacy HTML, local assets, external CSS/JS, "
        f"balanced CSS, {len(index_parser.jsonld_scripts)} JSON-LD blocks, "
        f"{len(index_parser.ids)} homepage IDs, and {len(anchors)} llms.txt anchors."
    )


if __name__ == "__main__":
    main()
