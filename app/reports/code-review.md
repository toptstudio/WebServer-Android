# Automated source cleanup and production optimization

- Java source is formatted with google-java-format 1.28.0.
- Java bytecode is shrunk, optimized, and obfuscated by R8 during APK compilation.
- Java source is not whitespace-stripped: doing so does not reduce APK size and harms diagnostics.
- High-confidence AI editing narration is removed using Pygments language lexers; licenses, documentation, TODO/FIXME, security and tool directives are preserved.

## Embedded CSS and HTML minification

## Embedded CSS minification
- WebUiCss.CSS: 50918 -> 49346 characters.
- WebUiCss.ERROR_404_CSS: 1390 -> 1374 characters.

## Embedded HTML minification
- WebUiHtml.FRAG_HEAD: 989 -> 986 characters.
- WebUiHtml.FRAG_TOP: 6083 -> 4124 characters.
- WebUiHtml.FRAG_BOTTOM: 10366 -> 8182 characters.
- Embedded WebIcons expressions preserved: 23.

## Documentation HTML minification
- docs/index.html: 566952 -> 566952 bytes.

## JavaScript minification
- app/res/raw/web_ui_script.js: 95128 -> 95128 bytes.
- app/worker/worker.mjs: 9887 -> 9887 bytes.
- docs/sw.js: 3380 -> 2667 bytes.
- Java files formatted successfully.

## Final validation
- JavaScript syntax checks passed.
- Cloudflare Worker source/resource match.
