#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p app/reports
REPORT=app/reports/code-review.md

clean_comments() {
  python3 .github/scripts/clean-ai-comments.py \
    app/src app/res/raw app/worker docs \
    --report app/reports/ai-comments-removed.md
}

initialize_report() {
  {
    echo '# Automated source cleanup and production optimization'
    echo
    echo '- Java source is formatted with google-java-format 1.28.0.'
    echo '- Java bytecode is shrunk, optimized, and obfuscated by R8 during APK compilation.'
    echo '- Java source is not whitespace-stripped: doing so does not reduce APK size and harms diagnostics.'
    echo '- High-confidence AI editing narration is removed using Pygments language lexers; licenses, documentation, TODO/FIXME, security and tool directives are preserved.'
    echo
    echo '## Embedded CSS and HTML minification'
  } > "$REPORT"
}

minify_embedded_assets() {
  PHASE="$1"
  python3 .github/scripts/minify-embedded-assets.py \
    --phase "$PHASE" \
    --css-java app/src/studio/topt/webserver/web/WebUiCss.java \
    --html-java app/src/studio/topt/webserver/web/WebUiHtml.java \
    --html-root docs \
    --report "$REPORT"
}

minify_script() {
  INPUT="$1"
  MODE="$2"
  EXT="${INPUT##*.}"
  TEMP="${INPUT%.*}.quality-temp.${EXT}"
  if [[ "$MODE" == module ]]; then
    npx --yes terser@5.43.1 "$INPUT" --module --compress --mangle --keep-fnames --output "$TEMP"
  else
    npx --yes terser@5.43.1 "$INPUT" --compress --mangle --keep-fnames --output "$TEMP"
  fi
  node --check "$TEMP"
  BEFORE=$(wc -c < "$INPUT")
  AFTER=$(wc -c < "$TEMP")
  if (( AFTER < BEFORE )); then
    mv "$TEMP" "$INPUT"
  else
    rm -f "$TEMP"
    AFTER="$BEFORE"
  fi
  printf -- '- %s: %s -> %s bytes.\n' "$INPUT" "$BEFORE" "$AFTER" | tee -a "$REPORT"
}

minify_javascript() {
  {
    echo
    echo '## JavaScript minification'
  } >> "$REPORT"

  minify_script app/res/raw/web_ui_script.js script
  if ! cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js; then
    echo 'Cloudflare Worker source/resource are out of sync before minification.' >&2
    exit 1
  fi
  minify_script app/worker/worker.mjs module
  cp app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js
  minify_script docs/sw.js script
}

format_java() {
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
  printf '%s\n' '- Java files formatted successfully.' >> "$REPORT"
}

validate_outputs() {
  {
    echo
    echo '## Final validation'
  } >> "$REPORT"
  node --check app/res/raw/web_ui_script.js
  node --check app/worker/worker.mjs
  node --check docs/sw.js
  cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js || {
    echo 'Cloudflare Worker source/resource mismatch after minification.' >&2
    exit 1
  }
  printf '%s\n' '- JavaScript syntax checks passed.' '- Cloudflare Worker source/resource match.' >> "$REPORT"
  git diff --check
}

case "${1:-all}" in
  comments) clean_comments ;;
  report-init) initialize_report ;;
  embedded-css) minify_embedded_assets css ;;
  embedded-html-prepare) minify_embedded_assets html-prepare ;;
  embedded-html-minify) minify_embedded_assets html-minify ;;
  embedded-html-dynamic) minify_embedded_assets html-dynamic ;;
  embedded-html-css-boundary) minify_embedded_assets html-css-boundary ;;
  embedded-html-closing-boundary) minify_embedded_assets html-closing-boundary ;;
  embedded-html-style-opening) minify_embedded_assets html-style-opening ;;
  embedded-html-style-closing) minify_embedded_assets html-style-closing ;;
  embedded-html-style-boundary)
    minify_embedded_assets html-style-opening
    minify_embedded_assets html-style-closing
    ;;
  embedded-html-split)
    minify_embedded_assets html-dynamic
    minify_embedded_assets html-css-boundary
    minify_embedded_assets html-closing-boundary
    minify_embedded_assets html-style-boundary
    ;;
  embedded-html-icons) minify_embedded_assets html-icons ;;
  embedded-html-write) minify_embedded_assets html-write ;;
  embedded-html-restore)
    minify_embedded_assets html-split
    minify_embedded_assets html-icons
    minify_embedded_assets html-write
    ;;
  embedded-html)
    minify_embedded_assets html-prepare
    minify_embedded_assets html-minify
    minify_embedded_assets html-split
    minify_embedded_assets html-icons
    minify_embedded_assets html-write
    ;;
  docs-html) minify_embedded_assets docs ;;
  embedded)
    minify_embedded_assets css
    minify_embedded_assets html
    minify_embedded_assets docs
    ;;
  javascript) minify_javascript ;;
  format-java) format_java ;;
  validate) validate_outputs ;;
  all)
    clean_comments
    initialize_report
    minify_embedded_assets
    minify_javascript
    format_java
    validate_outputs
    ;;
  *)
    echo "Usage: $0 {comments|report-init|embedded-css|embedded-html-prepare|embedded-html-minify|embedded-html-dynamic|embedded-html-css-boundary|embedded-html-closing-boundary|embedded-html-style-opening|embedded-html-style-closing|embedded-html-style-boundary|embedded-html-split|embedded-html-icons|embedded-html-write|embedded-html-restore|embedded-html|docs-html|embedded|javascript|format-java|validate|all}" >&2
    exit 2
    ;;
esac
