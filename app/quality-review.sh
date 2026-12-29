#!/usr/bin/env bash
set -Eeuo pipefail

ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

REPORT="app/reports/code-review.md"
JAVA_REPORT="app/reports/java-source-minification.md"
mkdir -p app/reports

require_tool() {
  command -v "$1" >/dev/null 2>&1 || {
    printf 'ERROR: required command not found: %s\n' "$1" >&2
    exit 127
  }
}

clean_comments() {
  python3 .github/scripts/clean-ai-comments.py \
    app .github/scripts .github/workflows docs \
    --report app/reports/ai-comments-removed.md
}

run_tests() {
  require_tool python3
  python3 .github/scripts/test_clean_ai_comments.py
  python3 .github/scripts/test_minify_embedded_assets.py
  python3 .github/scripts/test_minify_java_source.py
  python3 .github/scripts/test_unminify_java_source.py
  python3 .github/scripts/test_minify_xml_assets.py
  python3 .github/scripts/test_log_storage_contract.py
  python3 .github/scripts/test_cloudflare_guide_ui.py
  bash -n app/quality-review.sh
}

initialize_report() {
  {
    echo '# Automated source cleanup and production optimization'
    echo
    echo '- JavaScript, CSS, HTML, Java, Android XML, SVG, and documentation assets use language-aware minification.'
    echo '- Java source is restored to readable formatting with a separate unminifier, then token-aware minification removes insignificant whitespace and nontechnical comments.'
    echo '- Javadocs, legal notices, CodeQL/compiler directives, TODO/FIXME markers, and useful technical/security explanations are preserved.'
    echo '- Java bytecode is independently shrunk, optimized, and obfuscated by R8 during APK compilation.'
    echo '- AI editing narration is removed using language-aware lexers without editing string literals.'
    echo
    echo '## Embedded CSS, HTML, and documentation minification'
  } > "$REPORT"
}

minify_embedded_assets() {
  local phase="${1:-all}"
  python3 .github/scripts/minify-embedded-assets.py \
    --phase "$phase" \
    --css-java app/src/studio/topt/webserver/web/WebUiCss.java \
    --html-java app/src/studio/topt/webserver/web/WebUiHtml.java \
    --html-root docs \
    --report "$REPORT"
}

minify_script() {
  local input="$1"
  local mode="$2"
  local extension
  local temp_dir temp before after candidate disposition
  extension="$(basename "$input" | sed 's/.*\.//')"
  temp_dir="$(mktemp -d "$(dirname "$input")/.quality-minify.XXXXXX")"
  temp="$temp_dir/output.$extension"

  if [[ "$mode" == "module" ]]; then
    if ! npx --yes terser@5.43.1 "$input" --module --compress passes=3 --mangle --output "$temp"; then
      rm -rf "$temp_dir"
      printf 'ERROR: Terser failed for ES module: %s\n' "$input" >&2
      return 1
    fi
  else
    if ! npx --yes terser@5.43.1 "$input" --compress passes=3 --mangle --output "$temp"; then
      rm -rf "$temp_dir"
      printf 'ERROR: Terser failed for script: %s\n' "$input" >&2
      return 1
    fi
  fi

  if [[ ! -s "$temp" ]]; then
    rm -rf "$temp_dir"
    printf 'ERROR: minifier produced an empty file: %s\n' "$input" >&2
    return 1
  fi
  if ! node --check "$temp"; then
    rm -rf "$temp_dir"
    printf 'ERROR: minified JavaScript failed syntax validation: %s\n' "$input" >&2
    return 1
  fi

  before="$(wc -c < "$input" | tr -d '[:space:]')"
  candidate="$(wc -c < "$temp" | tr -d '[:space:]')"
  if (( candidate < before )); then
    chmod 0644 "$temp"
    mv "$temp" "$input"
    after="$candidate"
    disposition="minified"
  else
    after="$before"
    disposition="original retained; candidate was not smaller"
  fi
  rm -rf "$temp_dir"

  printf -- '- %s: %s -> %s bytes (candidate: %s; %s).\n' \
    "$input" "$before" "$after" "$candidate" "$disposition" | tee -a "$REPORT"
}

minify_xml_assets() {
  require_tool python3
  python3 .github/scripts/minify-xml-assets.py app/AndroidManifest.xml app/res docs/sitemap.xml --report "$REPORT"
}

validate_xml_assets() {
  require_tool python3
  python3 .github/scripts/minify-xml-assets.py --check app/AndroidManifest.xml app/res docs/sitemap.xml
}

minify_javascript() {
  require_tool node
  require_tool npx
  {
    echo
    echo '## JavaScript source minification'
  } >> "$REPORT"

  if ! cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js; then
    echo 'Cloudflare Worker source/resource are out of sync before minification.' >&2
    exit 1
  fi

  local input mode count=0
  while IFS= read -r -d '' input; do
    [[ "$input" == "app/res/raw/cloudflare_worker_mjs.js" ]] && continue
    case "$input" in
      *.mjs) mode="module" ;;
      *) mode="script" ;;
    esac
    minify_script "$input" "$mode"
    if [[ "$input" == "app/worker/worker.mjs" ]]; then
      cp app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js
    fi
    ((count += 1))
  done < <(
    find app/res/raw app/worker docs -type f \
      \( -name '*.js' -o -name '*.mjs' -o -name '*.cjs' \) -print0 | sort -z
  )

  if (( count == 0 )); then
    echo 'No JavaScript source files were found in runtime source directories.' >&2
    exit 1
  fi
  if ! cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js; then
    echo 'Cloudflare Worker source/resource are out of sync after minification.' >&2
    exit 1
  fi
}

format_java() {
  require_tool python3
  require_tool java
  require_tool curl
  require_tool sha256sum
  local version="1.28.0"
  local expected_sha="32342e7c1b4600f80df3471da46aee8012d3e1445d5ea1be1fb71289b07cc735"
  local jar="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/google-java-format-${version}-all-deps.jar"

  if [[ ! -s "$jar" ]]; then
    curl --fail --location --retry 3 --retry-all-errors --connect-timeout 20 \
      "https://github.com/google/google-java-format/releases/download/v${version}/google-java-format-${version}-all-deps.jar" \
      --output "$jar"
  fi
  printf '%s  %s\n' "$expected_sha" "$jar" | sha256sum --check --status || {
    rm -f "$jar"
    echo "google-java-format checksum verification failed." >&2
    exit 1
  }

  python3 .github/scripts/unminify-java-source.py app/src --formatter-jar "$jar"
  printf -- '- Readable Java formatting restored for the complete source tree using google-java-format %s.\n' "$version" >> "$REPORT"
}
minify_java() {
  require_tool python3
  local expected_files reported_files
  python3 .github/scripts/minify-java-source.py app/src --report "$JAVA_REPORT" --check
  python3 .github/scripts/minify-java-source.py app/src --report "$JAVA_REPORT"

  if grep -q '^## Files safely skipped' "$JAVA_REPORT"; then
    cat "$JAVA_REPORT" >&2
    echo "Java source compaction preflight failed; no Java sources were modified." >&2
    return 1
  fi

  expected_files="$(find app/src -type f -name '*.java' | wc -l | tr -d '[:space:]')"
  reported_files="$(grep -c '^| app/src/.*|' "$JAVA_REPORT" || true)"
  if [[ "$expected_files" != "$reported_files" ]]; then
    printf 'Java source compaction report mismatch: expected %s files, reported %s.\n' \
      "$expected_files" "$reported_files" >&2
    return 1
  fi

  {
    echo
    echo '## Java source minification'
    sed -n '3,8p' "$JAVA_REPORT"
    echo
    echo 'Every Java file is preflighted before changes; insignificant whitespace and nontechnical narration comments are removed.'
    echo 'String, character, and text-block contents plus required legal, documentation, security, and tooling comments are preserved.'
  } >> "$REPORT"
}

validate_javascript() {
  require_tool node
  local input checked=0
  while IFS= read -r -d '' input; do
    node --check "$input"
    ((checked += 1))
  done < <(find app/res/raw app/worker docs -type f \
    \( -name '*.js' -o -name '*.mjs' -o -name '*.cjs' \) -print0 | sort -z)
  if (( checked == 0 )); then
    echo 'No JavaScript runtime sources were syntax-checked.' >&2
    return 1
  fi
  echo "JavaScript syntax checks passed for $checked source/resource files."
}

validate_worker_sync() {
  cmp -s app/worker/worker.mjs app/res/raw/cloudflare_worker_mjs.js || {
    echo 'Cloudflare Worker source/resource mismatch after minification.' >&2
    exit 1
  }
  echo "Cloudflare Worker source/resource parity passed."
}

validate_temporary_files() {
  if find app/src app/res app/worker docs -type f \
      \( -name '*.quality-temp.*' -o -name '*.quality-minify.*' -o -name '.xml-minify-*' -o -name '*.tmp.js' -o -name '*.tmp.mjs' \) \
      -print -quit | grep -q .; then
    echo 'Temporary minification files were left in the repository.' >&2
    exit 1
  fi
  echo "No temporary minification files remain."
}

validate_diff() {
  git diff --check
  echo "Whitespace and diff checks passed."
}

validate_outputs() {
  {
    echo
    echo '## Final validation'
  } >> "$REPORT"
  validate_javascript
  validate_xml_assets
  validate_worker_sync
  validate_temporary_files
  validate_diff
  printf '%s\\n' \
    '- JavaScript syntax checks passed for every standalone runtime entry.' \
    '- Cloudflare Worker source/resource byte match verified.' \
    '- No temporary minifier files remain.' \
    '- Whitespace/diff validation passed.' >> "$REPORT"
}

all() {
  run_tests
  clean_comments
  initialize_report
  minify_embedded_assets all
  minify_javascript
  minify_xml_assets
  format_java
  minify_java
  validate_outputs
}

case "${1:-all}" in
  comments) clean_comments ;;
  tests) run_tests ;;
  report-init) initialize_report ;;
  embedded-css) minify_embedded_assets css ;;
  embedded-html-prepare) minify_embedded_assets html-prepare ;;
  embedded-html-minify) minify_embedded_assets html-minify ;;
  embedded-html-minify-js) minify_embedded_assets html-minify-js ;;
  embedded-html-minify-css) minify_embedded_assets html-minify-css ;;
  embedded-html-dynamic) minify_embedded_assets html-dynamic ;;
  embedded-html-css-boundary) minify_embedded_assets html-css-boundary ;;
  embedded-html-closing-boundary) minify_embedded_assets html-closing-boundary ;;
  embedded-html-style-opening) minify_embedded_assets html-style-opening ;;
  embedded-html-style-closing) minify_embedded_assets html-style-closing ;;
  embedded-html-style-boundary) minify_embedded_assets html-style-boundary ;;
  embedded-html-split) minify_embedded_assets html-split ;;
  embedded-html-icons) minify_embedded_assets html-icons ;;
  embedded-html-write) minify_embedded_assets html-write ;;
  embedded-html-restore) minify_embedded_assets html-restore ;;
  embedded-html) minify_embedded_assets html ;;
  docs-html) minify_embedded_assets docs ;;
  embedded) minify_embedded_assets all ;;
  javascript) if [[ ! -s "$REPORT" ]]; then initialize_report; fi; minify_javascript ;;
  xml) if [[ ! -s "$REPORT" ]]; then initialize_report; fi; minify_xml_assets ;;
  validate-xml) validate_xml_assets ;;
  format-java|unminify-java) format_java ;;
  minify-java) minify_java ;;
  validate-javascript) validate_javascript ;;
  validate-worker-sync) validate_worker_sync ;;
  validate-temporary-files) validate_temporary_files ;;
  validate-diff) validate_diff ;;
  validate) validate_outputs ;;
  all) all ;;
  *)
    echo "Usage: $0 {tests|comments|report-init|embedded-css|embedded-html-prepare|embedded-html-minify|embedded-html-minify-js|embedded-html-minify-css|embedded-html-dynamic|embedded-html-css-boundary|embedded-html-closing-boundary|embedded-html-style-opening|embedded-html-style-closing|embedded-html-style-boundary|embedded-html-split|embedded-html-icons|embedded-html-write|embedded-html-restore|embedded-html|docs-html|embedded|javascript|format-java|unminify-java|minify-java|validate-javascript|xml|validate-xml|validate-worker-sync|validate-temporary-files|validate-diff|validate|all}" >&2
    exit 2
    ;;
esac
