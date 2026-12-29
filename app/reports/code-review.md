# Automated source cleanup and production optimization

- JavaScript, CSS, HTML, Java, Android XML, SVG, and documentation assets use language-aware minification.
- Java source is restored to readable formatting with a separate unminifier, then token-aware minification removes insignificant whitespace and nontechnical comments.
- Javadocs, legal notices, CodeQL/compiler directives, TODO/FIXME markers, and useful technical/security explanations are preserved.
- Java bytecode is independently shrunk, optimized, and obfuscated by R8 during APK compilation.
- AI editing narration is removed using language-aware lexers without editing string literals.

## Embedded CSS, HTML, and documentation minification

## Embedded CSS minification
- WebUiCss.CSS: 49346 -> 49346 characters.
- WebUiCss.ERROR_404_CSS: 1374 -> 1374 characters.

## Embedded HTML minification
- WebUiHtml.FRAG_HEAD: 948 -> 948 characters.
- WebUiHtml.FRAG_TOP: 4117 -> 4117 characters.
- WebUiHtml.FRAG_BOTTOM: 8176 -> 8176 characters.
- Embedded WebIcons expressions preserved: 23.

## Documentation HTML minification
- docs/index.html: 559145 -> 559145 bytes.

## JavaScript source minification
- app/res/raw/web_ui_script.js: 89239 -> 89239 bytes (candidate: 89239; original retained; candidate was not smaller).
- app/worker/worker.mjs: 9728 -> 9728 bytes (candidate: 9728; original retained; candidate was not smaller).
- docs/sw.js: 2665 -> 2665 bytes (candidate: 2665; original retained; candidate was not smaller).

## XML and SVG resource minification

- Files inspected: 99
- Files compacted: 1
- Files already compact: 98
- Bytes saved: 4,667
- `app/res/layout/activity_cloudflare_api_token_guide.xml`: 16,915 -> 12,248 bytes
- Readable Java formatting restored for the complete source tree using google-java-format 1.28.0.

## Java source minification
Files scanned: 53
Bytes before: 833986
Bytes after: 651399
Bytes saved: 182587 (21.89%)
Mode: write


Every Java file is preflighted before changes; insignificant whitespace and nontechnical narration comments are removed.
String, character, and text-block contents plus required legal, documentation, security, and tooling comments are preserved.
