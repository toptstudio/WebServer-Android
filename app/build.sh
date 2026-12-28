#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "\${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd -- "$SCRIPT_DIR/.." && pwd)"
[[ -z "\${JAVA_HOME:-}" ]] || PATH="$JAVA_HOME/bin:$PATH"
export PATH

fail() { printf 'ERROR: %s\n' "$1" >&2; exit 1; }
tool_path() {
    local value="$1"
    if [[ "$value" == */* ]]; then
        [[ -x "$value" ]] && printf '%s\n' "$value"
    else
        command -v "$value" 2>/dev/null
    fi
}

ANDROID_JAR="$PROJECT_DIR/android.jar"
DOCUMENTFILE_JAR="$PROJECT_DIR/documentfile/classes.jar"
R8_JAR="$PROJECT_DIR/r8.jar"
MANIFEST="$PROJECT_DIR/AndroidManifest.xml"
RES_DIR="$PROJECT_DIR/res"
SRC_DIR="$PROJECT_DIR/src"
GEN_DIR="$PROJECT_DIR/gen"
OBJ_DIR="$PROJECT_DIR/obj"
BIN_DIR="$PROJECT_DIR/bin"
KEYSTORE="$SCRIPT_DIR/debug.keystore"
KEY_ALIAS="androiddebugkey"
KEY_PASS="android"

AAPT2_BIN="$(tool_path "\${AAPT2:-aapt2}" || true)"
APKSIGNER_BIN="$(tool_path "\${APKSIGNER:-apksigner}" || true)"
MISSING=0

for tool in javac java keytool zip unzip find; do
    command -v "$tool" >/dev/null 2>&1 || {
        printf 'ERROR: Missing required tool: %s (JDK or build utility)\n' "$tool" >&2
        MISSING=1
    }
done
[[ -n "$AAPT2_BIN" ]] || { printf 'ERROR: Missing build tool: aapt2\n' >&2; MISSING=1; }
[[ -n "$APKSIGNER_BIN" ]] || { printf 'ERROR: Missing build tool: apksigner\n' >&2; MISSING=1; }
(( MISSING == 0 )) || exit 1

require_jar() {
    [[ -s "$1" ]] || {
        printf 'ERROR: Missing required JAR: %s\n' "$1" >&2
        MISSING=1
    }
}
require_file() {
    [[ -s "$1" ]] || {
        printf 'ERROR: Missing required file: %s\n' "$1" >&2
        MISSING=1
    }
}
require_dir() {
    [[ -d "$1" ]] || {
        printf 'ERROR: Missing required directory: %s\n' "$1" >&2
        MISSING=1
    }
}

require_jar "$ANDROID_JAR"
require_jar "$R8_JAR"
require_jar "$DOCUMENTFILE_JAR"
require_file "$MANIFEST"
require_file "$KEYSTORE"
require_dir "$RES_DIR"
require_dir "$SRC_DIR"
(( MISSING == 0 )) || exit 1

keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass "$KEY_PASS" -alias "$KEY_ALIAS" >/dev/null 2>&1 ||
    fail "Invalid debug keystore or missing alias '$KEY_ALIAS': $KEYSTORE. Run ./gen-debug-key.sh."

APK_NAME="\${APK_NAME:-WebServer-Android}"
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail "Invalid APK_NAME: use letters, numbers, dots, underscores, or hyphens."

rm -rf "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"

printf '[1/5] Compiling resources...\n'
"$AAPT2_BIN" compile -o "$GEN_DIR/compiled.zip" --dir "$RES_DIR"
"$AAPT2_BIN" link -I "$ANDROID_JAR" --manifest "$MANIFEST" --java "$GEN_DIR" -o "$BIN_DIR/resources.apk" "$GEN_DIR/compiled.zip"

OLD_R="$(find "$SRC_DIR" -type f -name R.java -print -quit || true)"
[[ -z "$OLD_R" ]] || rm -f "$OLD_R"

printf '[2/5] Compiling Java sources...\n'
JAVA_SOURCES=()
while IFS= read -r -d '' file; do JAVA_SOURCES+=("$file"); done < <(find "$SRC_DIR" "$GEN_DIR" -type f -name '*.java' -print0)
(( \${#JAVA_SOURCES[@]} > 0 )) || fail "No Java source files found."
javac -d "$OBJ_DIR" -classpath "$ANDROID_JAR:$DOCUMENTFILE_JAR" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "\${JAVA_SOURCES[@]}"

printf '[3/5] Converting classes to DEX...\n'
CLASS_FILES=()
while IFS= read -r -d '' file; do CLASS_FILES+=("$file"); done < <(find "$OBJ_DIR" -type f -name '*.class' -print0)
(( \${#CLASS_FILES[@]} > 0 )) || fail "Java compilation produced no class files."
DEX_JAR="$GEN_DIR/classes.jar"
java -Xmx"\${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" \
    --classpath "$DOCUMENTFILE_JAR" --output "$DEX_JAR" \
    "\${CLASS_FILES[@]}" "$DOCUMENTFILE_JAR"

printf '[4/5] Packaging unsigned APK...\n'
UNSIGNED_APK="$BIN_DIR/$APK_NAME-unsigned.apk"
cp "$BIN_DIR/resources.apk" "$UNSIGNED_APK"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN_DIR" >/dev/null
shopt -s nullglob
DEX_FILES=("$BIN_DIR"/*.dex)
shopt -u nullglob
(( \${#DEX_FILES[@]} > 0 )) || fail "No DEX files were produced."
for file in "\${DEX_FILES[@]}"; do
    (cd "$BIN_DIR" && zip -q "$UNSIGNED_APK" "\${file##*/}")
done

printf '[5/5] Signing APK...\n'
SIGNED_APK="$BIN_DIR/$APK_NAME-signed.apk"
"$APKSIGNER_BIN" sign --ks "$KEYSTORE" --ks-type JKS \
    --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" \
    --ks-key-alias "$KEY_ALIAS" -out "$SIGNED_APK" "$UNSIGNED_APK"
"$APKSIGNER_BIN" verify --verbose --print-certs "$SIGNED_APK" || fail "APK signature verification failed."

printf '\nBUILD SUCCESS\nUnsigned APK: %s\nSigned APK: %s\n' "$UNSIGNED_APK" "$SIGNED_APK"
