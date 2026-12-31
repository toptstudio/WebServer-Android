#!/usr/bin/env python3
"""Validate the two-page, inline-asset GitHub Pages site."""
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit
import re
import subprocess
import tempfile


class PageParser(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.ids = []
        self.stylesheets = []
        self.script_sources = []
        self.style_blocks = []
        self.script_blocks = []
        self.local_assets = []
        self.internal_links = []
        self._capture_kind = None
        self._capture_module = False
        self._capture_buffer = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if attrs.get("id"):
            self.ids.append(attrs["id"])

        if tag == "a" and (attrs.get("href") or "").startswith("#"):
            self.internal_links.append(attrs["href"][1:])

        if tag == "link":
            rel = (attrs.get("rel") or "").lower().split()
            href = attrs.get("href")
            if "stylesheet" in rel and href:
                self.stylesheets.append(href)
                self.local_assets.append(href)
            elif ("icon" in rel or ("alternate" in rel and attrs.get("type") == "text/plain")) and href:
                self.local_assets.append(href)

        if tag in ("img", "source") and attrs.get("src"):
            self.local_assets.append(attrs["src"])

        if tag == "script":
            src = attrs.get("src")
            if src:
                self.script_sources.append(src)
                self.local_assets.append(src)
            else:
                script_type = (attrs.get("type") or "").lower()
                if script_type not in ("application/ld+json", "application/json", "importmap"):
                    self._capture_kind = "script"
                    self._capture_module = script_type == "module"
                    self._capture_buffer = []

        elif tag == "style":
            self._capture_kind = "style"
            self._capture_module = False
            self._capture_buffer = []

    def handle_data(self, data):
        if self._capture_kind is not None:
            self._capture_buffer.append(data)

    def handle_endtag(self, tag):
        if tag == "script" and self._capture_kind == "script":
            self.script_blocks.append(("".join(self._capture_buffer), self._capture_module))
            self._capture_kind = None
            self._capture_buffer = []
        elif tag == "style" and self._capture_kind == "style":
            self.style_blocks.append("".join(self._capture_buffer))
            self._capture_kind = None
            self._capture_buffer = []


def parse_page(path):
    parser = PageParser()
    parser.feed(path.read_text(encoding="utf-8"))
    parser.close()
    return parser


def validate_css(source, label):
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
            if char == "\\":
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
            elif char == "\\":
                index += 2
                continue
            elif char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                if depth < 0:
                    raise SystemExit(f"Unexpected closing CSS brace in {label}")
        index += 1
    if depth != 0 or state != "normal":
        raise SystemExit(f"Unbalanced CSS syntax in {label}: depth={depth}, state={state}")
    if re.search(r"</style", source, re.IGNORECASE):
        raise SystemExit(f"Unexpected style closing tag inside CSS in {label}")


def validate_js(source, is_module, label):
    suffix = ".mjs" if is_module else ".js"
    with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=suffix) as handle:
        handle.write(source)
        handle.flush()
        subprocess.run(["node", "--check", handle.name], check=True)


def validate_local_assets(parser, label):
    for asset in parser.local_assets:
        if asset.startswith(("data:", "#")):
            continue
        parsed = urlsplit(asset)
        if parsed.scheme or parsed.netloc:
            continue
        relative = unquote(parsed.path).removeprefix("./")
        if not relative:
            continue
        if relative.endswith((".css", ".js", ".mjs", ".cjs")):
            raise SystemExit(f"{label} still references a separate CSS/JavaScript file: {asset}")
        local_path = Path("docs") / relative.lstrip("/")
        if not local_path.is_file():
            raise SystemExit(f"{label} references a missing local asset: {asset}")


def main():
    index_path = Path("docs/index.html")
    privacy_path = Path("docs/privacy.html")
    worker_path = Path("docs/sw.js")
    ratings_worker_path = Path("workers/ratings/worker.mjs")
    notices_path = Path("docs/THIRD-PARTY-NOTICES.txt")
    llms_path = Path("docs/llms.txt")

    for path in (index_path, privacy_path, worker_path, ratings_worker_path, notices_path, llms_path):
        if not path.is_file() or not path.stat().st_size:
            raise SystemExit(f"Required website file is missing or empty: {path}")

    subprocess.run(["node", "--check", str(worker_path)], check=True)
    subprocess.run(["node", "--check", str(ratings_worker_path)], check=True)
    index = parse_page(index_path)
    privacy = parse_page(privacy_path)

    if len(index.style_blocks) != 1:
        raise SystemExit(f"Homepage must have exactly one inline stylesheet; found {len(index.style_blocks)}.")
    if len(privacy.style_blocks) != 1:
        raise SystemExit(f"Privacy page must have exactly one inline stylesheet; found {len(privacy.style_blocks)}.")
    if sum(1 for _, is_module in index.script_blocks if is_module) != 1:
        raise SystemExit("Homepage must contain exactly one inline JavaScript module.")
    # The privacy page intentionally carries the site's protected Google
    # Tag Manager bootstrap and GA4 configuration. Permit those two exact
    # inline integrations, but reject any additional inline JavaScript.
    if len(privacy.script_blocks) != 2:
        raise SystemExit(
            "Privacy page must contain exactly the protected GTM and GA4 inline scripts; "
            f"found {len(privacy.script_blocks)}."
        )

    privacy_inline = [source for source, _ in privacy.script_blocks]
    gtm_scripts = [source for source in privacy_inline if "GTM-P4GQHXLL" in source]
    ga4_scripts = [source for source in privacy_inline if "G-KRNSJEMWGM" in source]
    if len(gtm_scripts) != 1 or len(ga4_scripts) != 1:
        raise SystemExit("Privacy page is missing or duplicates a protected GTM or GA4 inline script.")
    if len(privacy.script_sources) != 1 or not any(
        "googletagmanager.com/gtag/js?id=G-KRNSJEMWGM" in source
        for source in privacy.script_sources
    ):
        raise SystemExit("Privacy page must keep exactly one protected GA4 external script.")
    if any(is_module for _, is_module in privacy.script_blocks):
        raise SystemExit("Privacy page protected analytics scripts must remain classic scripts.")

    validate_css(index.style_blocks[0], "homepage")
    validate_css(privacy.style_blocks[0], "privacy page")

    for label, parser in (("Homepage", index), ("Privacy page", privacy)):
        validate_local_assets(parser, label)

    for number, (source, is_module) in enumerate(index.script_blocks, start=1):
        if not source.strip():
            raise SystemExit(f"Homepage inline script {number} is empty.")
        validate_js(source, is_module, f"homepage inline script {number}")

    for number, (source, is_module) in enumerate(privacy.script_blocks, start=1):
        if not source.strip():
            raise SystemExit(f"Privacy page inline script {number} is empty.")
        validate_js(source, is_module, f"privacy page inline script {number}")

    homepage_script = "\n".join(source for source, _ in index.script_blocks)
    if "@license" in homepage_script or re.search(r"Copyright\s*\(c\)", homepage_script, re.IGNORECASE):
        raise SystemExit("A third-party license/copyright banner remains embedded in the homepage JavaScript.")

    notices = notices_path.read_text(encoding="utf-8")
    notice_count = len(re.findall(r"/\*\*[\s\S]*?@license[\s\S]*?\*/", notices))
    if notice_count < 8 or "Copyright (c)" not in notices:
        raise SystemExit("Third-party license/copyright notices are missing or incomplete.")
    for parser, label in ((index, "Homepage"), (privacy, "Privacy page")):
        if not any("THIRD-PARTY-NOTICES.txt" in asset for asset in parser.local_assets):
            raise SystemExit(f"{label} does not link to THIRD-PARTY-NOTICES.txt.")

    duplicate_ids = sorted({value for value in index.ids if index.ids.count(value) > 1})
    if duplicate_ids:
        raise SystemExit("Duplicate homepage IDs: " + ", ".join(duplicate_ids))
    missing_static_links = sorted(set(index.internal_links) - set(index.ids))
    if missing_static_links:
        raise SystemExit("Homepage links target missing static IDs: " + ", ".join(missing_static_links))

    llms = llms_path.read_text(encoding="utf-8")
    anchors = set(re.findall(r"https://webserver[.]toptstudio[.]xyz/#([A-Za-z0-9_-]+)", llms))
    missing = []
    for anchor in sorted(anchors - set(index.ids)):
        id_pattern = rf"""\bid\s*:\s*["']{re.escape(anchor)}["']"""
        target_pattern = rf"""\btarget\s*:\s*["']{re.escape(anchor)}["']"""
        if not re.search(id_pattern, homepage_script) and not re.search(target_pattern, homepage_script):
            missing.append(anchor)
    if missing:
        raise SystemExit("llms.txt anchors missing from HTML and app module: " + ", ".join(missing))

    print(
        f"Validated homepage and privacy HTML, inline CSS, {len(index.script_blocks)} inline JavaScript "
        f"blocks, service worker, local assets, {notice_count} third-party notices, "
        f"and {len(anchors)} llms.txt anchors."
    )


if __name__ == "__main__":
    main()
