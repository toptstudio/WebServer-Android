#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p app/reports
python3 .github/scripts/clean-ai-comments.py app/src app/res/raw app/worker --report app/reports/ai-comments-removed.md
REPORT=app/reports/code-review.md
{
 echo '# Automated code review and optimization'
 echo
 echo '- Java bytecode is shrunk, optimized, and obfuscated by R8 during the APK build.'
 echo '- R8 writes automatically detected removed-code and mapping reports.'
 echo '- Only exact standalone AI status comments are removed; license, technical, TODO, FIXME, security, and tool comments are preserved.'
 echo
 echo '## Web asset minification'
} > "$REPORT"
minify_script(){
 INPUT="$1"; MODE="$2"; EXT="${INPUT##*.}"; TEMP="${INPUT%.*}.quality-temp.${EXT}"
 if [[ "$MODE" == module ]]; then npx --yes terser@5.43.1 "$INPUT" --module --compress --mangle --keep-fnames --output "$TEMP"; else npx --yes terser@5.43.1 "$INPUT" --compress --mangle --keep-fnames --output "$TEMP"; fi
 node --check "$TEMP"
 BEFORE=$(wc -c < "$INPUT"); AFTER=$(wc -c < "$TEMP")
 if (( AFTER < BEFORE )); then mv "$TEMP" "$INPUT"; else rm -f "$TEMP"; AFTER="$BEFORE"; fi
 printf -- '- %s: %s -> %s bytes.\n' "$INPUT" "$BEFORE" "$AFTER" | tee -a "$REPORT"
}
minify_script app/res/raw/web_ui_script.js script
if ! cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js; then echo 'Cloudflare Worker source/resource are out of sync.' >&2; exit 1; fi
minify_script app/worker/worker.mjs module
cp app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js
node --check app/res/raw/web_ui_script.js
node --check app/worker/worker.mjs
{
 echo
 echo '- Java sources are compiled by javac and processed by R8.'
 echo '- Hosted Web UI and Cloudflare Worker passed Node syntax checks.'
 echo '- Java-embedded HTML/CSS was not rewritten with unsafe generic text minification.'
} >> "$REPORT"
git diff --check
