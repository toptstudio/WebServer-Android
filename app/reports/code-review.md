# Automated source cleanup and production optimization

- App runtime JavaScript, embedded HTML/CSS, Java, Android XML, and SVG assets use language-aware minification.
- Java source is restored to readable formatting with a separate unminifier, then token-aware minification removes insignificant whitespace and nontechnical comments.
- Javadocs, legal notices, CodeQL/compiler directives, TODO/FIXME markers, and useful technical/security explanations are preserved.
- Java bytecode is independently shrunk, optimized, and obfuscated by R8 during APK compilation.
- AI editing narration is removed using language-aware lexers without editing string literals.

## Embedded CSS and HTML minification

## Embedded CSS minification
- WebUiCss.CSS: 49346 -> 49346 characters.
- WebUiCss.ERROR_404_CSS: 1374 -> 1374 characters.

## Embedded HTML minification
- WebUiHtml.FRAG_HEAD: 948 -> 948 characters.
- WebUiHtml.FRAG_TOP: 4117 -> 4117 characters.
- WebUiHtml.FRAG_BOTTOM: 8176 -> 8176 characters.
- Embedded WebIcons expressions preserved: 23.

## JavaScript source minification
- app/res/raw/web_ui_script.js: 89239 -> 89239 bytes (candidate: 89239; original retained; candidate was not smaller).
- app/worker/worker.mjs: 9728 -> 9728 bytes (candidate: 9728; original retained; candidate was not smaller).

## XML and SVG resource minification

- Files inspected: 98
- Files compacted: 0
- Files already compact: 98
- Bytes saved: 0
- Readable Java formatting restored for the complete source tree using google-java-format 1.28.0.

## Java source minification
Files scanned: 54
Bytes before: 851128
Bytes after: 665036
Bytes saved: 186092 (21.86%)
Mode: write


Every Java file is preflighted before changes; insignificant whitespace and nontechnical narration comments are removed.
String, character, and text-block contents plus required legal, documentation, security, and tooling comments are preserved.
