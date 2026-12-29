# Automated code review and optimization

- Java source formatting uses google-java-format 1.28.0.
- Java source is formatted, not source-minified; R8 shrinks, optimizes, and obfuscates compiled bytecode.
- R8 writes automatically detected removed-code and mapping reports.
- Exact AI editing-status comments are removed, including inline trailing comments; technical, security, TODO, FIXME, license, and tool comments are preserved.

## Web asset minification
- app/res/raw/web_ui_script.js: 119101 -> 95230 bytes.
- app/worker/worker.mjs: 13029 -> 9887 bytes.

- Java sources are formatted by google-java-format, compiled by javac, and processed by R8.
- Hosted Web UI and Cloudflare Worker passed Node syntax checks.
- Java-embedded HTML/CSS was not rewritten with unsafe generic text minification.
