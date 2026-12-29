# Automated source cleanup and production optimization

- JavaScript, embedded JavaScript, CSS, HTML, and documentation assets are minified with pinned tools.
- Java source is token-safely compacted after formatting; literals and original newline positions are preserved.
- Javadocs, license notices, CodeQL directives, TODO/FIXME markers, and protocol/security explanations are preserved.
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
- Java formatting completed for 51 source files.

## Java source minification
Files scanned: 51
Bytes before: 800969
Bytes after: 645013
Bytes saved: 155956 (19.47%)
Mode: write


Every Java file is preflighted before changes; the report records its byte-level result.
String, character, and text-block contents plus original CR/LF line endings are preserved.
