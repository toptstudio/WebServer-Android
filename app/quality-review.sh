#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p app/reports
JAVA_FORMAT_VERSION="1.28.0"
JAVA_FORMAT_SHA256="32342e7c1b4600f80df3471da46aee8012d3e1445d5ea1be1fb71289b07cc735"
JAVA_FORMAT_JAR="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/google-java-format-${JAVA_FORMAT_VERSION}-all-deps.jar"
if [[ ! -s "$JAVA_FORMAT_JAR" ]]; then
  curl --fail --location --retry 3 --connect-timeout 20 \
    "https://github.com/google/google-java-format/releases/download/v${JAVA_FORMAT_VERSION}/google-java-format-${JAVA_FORMAT_VERSION}-all-deps.jar" \
    --output "$JAVA_FORMAT_JAR"
fi
printf '%s  %s\n' "$JAVA_FORMAT_SHA256" "$JAVA_FORMAT_JAR" | sha256sum --check --status || {
  echo "google-java-format checksum verification failed." >&2
  exit 1
}
mapfile -d '' JAVA_FILES < <(find app/src -type f -name '*.java' -print0)
if (( ${#JAVA_FILES[@]} > 0 )); then
  java -jar "$JAVA_FORMAT_JAR" --replace "${JAVA_FILES[@]}"
fi
python3 .github/scripts/test_clean_ai_comments.py
python3 .github/scripts/clean-ai-comments.py app/src app/res/raw app/worker --report app/reports/ai-comments-removed.md
REPORT=app/reports/code-review.md
{
 echo '# Automated code review and optimization'
 echo
 echo "- Java source formatting uses google-java-format ${JAVA_FORMAT_VERSION}."
 echo '- Java source is formatted, not source-minified; R8 shrinks, optimizes, and obfuscates compiled bytecode.'
 echo '- R8 writes automatically detected removed-code and mapping reports.'
 echo '- Exact AI editing-status comments are removed, including inline trailing comments; technical, security, TODO, FIXME, license, and tool comments are preserved.'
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
 echo '- Java sources are formatted by google-java-format, compiled by javac, and processed by R8.'
 echo '- Hosted Web UI and Cloudflare Worker passed Node syntax checks.'
 echo '- Java-embedded HTML/CSS was not rewritten with unsafe generic text minification.'
} >> "$REPORT"
git diff --check
