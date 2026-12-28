#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
[[ -z "${JAVA_HOME:-}" ]] || PATH="$JAVA_HOME/bin:$PATH"
export PATH

fail() { printf 'ERROR: %s\\n' "$1" >&2; exit 1; }
missing() { printf 'ERROR: Missing %s: %s\\n' "$1" "$2" >&2; MISSING=1; }
tool() { [[ "$1" == */* ]] && { [[ -x "$1" ]] && printf '%s\\n' "$1"; } || command -v "$1" 2>/dev/null; }

ANDROID_JAR="$ROOT/android.jar"; R8_JAR="$ROOT/r8.jar"
DOCUMENTFILE_JAR="$ROOT/documentfile/classes.jar"; KEYSTORE="$ROOT/debug.keystore"
AAPT2_BIN="$(tool "${AAPT2:-aapt2}" || true)"
APKSIGNER_BIN="$(tool "${APKSIGNER:-apksigner}" || true)"
MISSING=0

for t in javac java keytool; do command -v "$t" >/dev/null 2>&1 || missing 'JDK tool' "$t"; done
for t in zip unzip find; do command -v "$t" >/dev/null 2>&1 || missing 'utility' "$t"; done
[[ -n "$AAPT2_BIN" ]] || missing 'APK tool' aapt2
[[ -n "$APKSIGNER_BIN" ]] || missing 'APK tool' apksigner
for f in "$ANDROID_JAR" "$R8_JAR" "$DOCUMENTFILE_JAR" "$ROOT/AndroidManifest.xml"; do [[ -s "$f" ]] || missing 'required file' "$f"; done
for d in "$ROOT/res" "$ROOT/src"; do [[ -d "$d" ]] || missing 'required directory' "$d"; done
(( MISSING == 0 )) || exit 1
keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass android -alias androiddebugkey >/dev/null 2>&1 ||
    fail "Invalid debug keystore or missing alias 'androiddebugkey': $KEYSTORE. Run ./gen-debug-key.sh."

APK_NAME="${APK_NAME:-WebServer-Android}"
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail "Invalid APK_NAME: use letters, numbers, dots, underscores, or hyphens."
GEN="$ROOT/gen"; OBJ="$ROOT/obj"; BIN="$ROOT/bin"
rm -rf "$GEN" "$OBJ" "$BIN"; mkdir -p "$GEN" "$OBJ" "$BIN"

printf '[1/5] Compiling resources...\\n'
"$AAPT2_BIN" compile -o "$GEN/compiled.zip" --dir "$ROOT/res"
"$AAPT2_BIN" link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --java "$GEN" -o "$BIN/resources.apk" "$GEN/compiled.zip"
OLD_R="$(find "$ROOT/src" -type f -name R.java -print -quit || true)"
[[ -z "$OLD_R" ]] || rm -f "$OLD_R"

printf '[2/5] Compiling Java sources...\\n'
JAVA_SOURCES=()
while IFS= read -r -d '' f; do JAVA_SOURCES+=("$f"); done < <(find "$ROOT/src" "$GEN" -type f -name '*.java' -print0)
(( ${#JAVA_SOURCES[@]} )) || fail "No Java source files found."
javac -d "$OBJ" -classpath "$ANDROID_JAR:$DOCUMENTFILE_JAR" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "${JAVA_SOURCES[@]}"

printf '[3/5] Converting classes to DEX...\\n'
CLASS_FILES=()
while IFS= read -r -d '' f; do CLASS_FILES+=("$f"); done < <(find "$OBJ" -type f -name '*.class' -print0)
(( ${#CLASS_FILES[@]} )) || fail "Java compilation produced no class files."
DEX_JAR="$GEN/classes.jar"
java -Xmx"${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" \
    --classpath "$DOCUMENTFILE_JAR" --output "$DEX_JAR" "${CLASS_FILES[@]}" "$DOCUMENTFILE_JAR"

printf '[4/5] Packaging unsigned APK...\\n'
UNSIGNED="$BIN/$APK_NAME-unsigned.apk"; cp "$BIN/resources.apk" "$UNSIGNED"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN" >/dev/null
shopt -s nullglob; DEX_FILES=("$BIN"/*.dex); shopt -u nullglob
(( ${#DEX_FILES[@]} )) || fail "No DEX files were produced."
for f in "${DEX_FILES[@]}"; do (cd "$BIN" && zip -q "$UNSIGNED" "${f##*/}"); done

printf '[5/5] Signing APK...\\n'
SIGNED="$BIN/$APK_NAME-signed.apk"
"$APKSIGNER_BIN" sign --ks "$KEYSTORE" --ks-type JKS --ks-pass pass:android --key-pass pass:android \
    --ks-key-alias androiddebugkey -out "$SIGNED" "$UNSIGNED"
"$APKSIGNER_BIN" verify --verbose --print-certs "$SIGNED" || fail "APK signature verification failed."
printf '\\nBUILD SUCCESS\\nUnsigned APK: %s\\nSigned APK: %s\\n' "$UNSIGNED" "$SIGNED"
