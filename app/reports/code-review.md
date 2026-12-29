# Automated source cleanup and production optimization

- JavaScript, embedded JavaScript, CSS, HTML, and documentation assets are minified with pinned tools.
- Java source is token-safely compacted after formatting; literals and original newline positions are preserved.
- Javadocs, license notices, CodeQL directives, TODO/FIXME markers, and protocol/security explanations are preserved.
- Java bytecode is independently shrunk, optimized, and obfuscated by R8 during APK compilation.
- AI editing narration is removed using language-aware lexers without editing string literals.

## Embedded CSS, HTML, and documentation minification

## JavaScript source minification
- app/res/raw/web_ui_script.js: 95128 -> 95110 bytes.
- app/worker/worker.mjs: 9887 -> 9887 bytes.
- docs/sw.js: 2667 -> 2665 bytes.
- Java formatting completed for 51 source files.

## Java source minification
Files scanned: 47
Bytes before: 655551
Bytes after: 531595
Bytes saved: 123956 (18.91%)


Java source compaction keeps compiler line positions and preserves required comments and all literal contents.
