#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
[[ -z "${JAVA_HOME:-}" ]] || PATH="$JAVA_HOME/bin:$PATH"
export PATH

fail() { printf 'ERROR: %s\n' "$1" >&2; exit 1; }
missing_tool() { printf "ERROR: '%s' was not found on PATH. %s\n" "$1" "$2" >&2; exit 1; }

ANDROID_JAR="${ANDROID_JAR:-$ROOT/android.jar}"
R8_JAR="${R8_JAR:-$ROOT/r8.jar}"
DOCUMENTFILE_JAR="${DOCUMENTFILE_JAR:-$ROOT/documentfile/classes.jar}"
KEYSTORE="$ROOT/debug.keystore"
AAPT2_CMD="${AAPT2:-aapt2}"
APKSIGNER_CMD="${APKSIGNER:-apksigner}"

command -v "$AAPT2_CMD" >/dev/null 2>&1 || missing_tool "$AAPT2_CMD" "Install the aapt2 build tool or set AAPT2 to its executable path."
command -v "$APKSIGNER_CMD" >/dev/null 2>&1 || missing_tool "$APKSIGNER_CMD" "Install the apksigner build tool or set APKSIGNER to its executable path."
command -v javac >/dev/null 2>&1 || missing_tool javac "Install a Java JDK."
command -v java >/dev/null 2>&1 || missing_tool java "Install a Java runtime."
command -v keytool >/dev/null 2>&1 || missing_tool keytool "Install a Java JDK."
command -v zip >/dev/null 2>&1 || missing_tool zip "Install the zip utility."
command -v unzip >/dev/null 2>&1 || missing_tool unzip "Install the unzip utility."
command -v find >/dev/null 2>&1 || missing_tool find "Install the find utility."

AAPT2_BIN="$(command -v "$AAPT2_CMD")"
APKSIGNER_BIN="$(command -v "$APKSIGNER_CMD")"

for file in "$ANDROID_JAR" "$DOCUMENTFILE_JAR" "$R8_JAR"; do
    if [[ ! -s "$file" ]]; then
        printf 'ERROR: Required build dependency not found or empty: %s\n' "$file" >&2
        printf 'Set ANDROID_JAR, DOCUMENTFILE_JAR, and R8_JAR to local dependency files, or place them at their default paths inside %s.\n' "$ROOT" >&2
        exit 1
    fi
done
for file in "$ROOT/AndroidManifest.xml"; do
    [[ -s "$file" ]] || fail "Required project file not found or empty: $file"
done
for dir in "$ROOT/res" "$ROOT/src"; do
    [[ -d "$dir" ]] || fail "Required project directory not found: $dir"
done
keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass android -alias androiddebugkey >/dev/null 2>&1 ||
    fail "Invalid debug keystore or missing alias 'androiddebugkey': $KEYSTORE. Run ./gen-debug-key.sh."

APK_NAME="${APK_NAME:-WebServer-Android}"
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail "Invalid APK_NAME: use letters, numbers, dots, underscores, or hyphens."
GEN="$ROOT/gen"; OBJ="$ROOT/obj"; BIN="$ROOT/bin"
rm -rf "$GEN" "$OBJ" "$BIN"; mkdir -p "$GEN" "$OBJ" "$BIN"

printf '[1/5] Compiling resources...\n'
"$AAPT2_BIN" compile -o "$GEN/compiled.zip" --dir "$ROOT/res"
"$AAPT2_BIN" link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --java "$GEN" -o "$BIN/resources.apk" "$GEN/compiled.zip"
OLD_R="$(find "$ROOT/src" -type f -name R.java -print -quit || true)"
[[ -z "$OLD_R" ]] || rm -f "$OLD_R"

printf '[2/5] Compiling Java sources...\n'
JAVA_SOURCES=()
while IFS= read -r -d '' f; do JAVA_SOURCES+=("$f"); done < <(find "$ROOT/src" "$GEN" -type f -name '*.java' -print0)
(( ${#JAVA_SOURCES[@]} )) || fail "No Java source files found."
javac -d "$OBJ" -classpath "$ANDROID_JAR:$DOCUMENTFILE_JAR" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "${JAVA_SOURCES[@]}"

printf '[3/5] Converting classes to DEX...\n'
CLASS_FILES=()
while IFS= read -r -d '' f; do CLASS_FILES+=("$f"); done < <(find "$OBJ" -type f -name '*.class' -print0)
(( ${#CLASS_FILES[@]} )) || fail "Java compilation produced no class files."
DEX_JAR="$GEN/classes.jar"
java -Xmx"${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" \
    --classpath "$DOCUMENTFILE_JAR" --output "$DEX_JAR" "${CLASS_FILES[@]}" "$DOCUMENTFILE_JAR"

printf '[4/5] Packaging unsigned APK...\n'
UNSIGNED="$BIN/$APK_NAME-unsigned.apk"; cp "$BIN/resources.apk" "$UNSIGNED"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN" >/dev/null
shopt -s nullglob; DEX_FILES=("$BIN"/*.dex); shopt -u nullglob
(( ${#DEX_FILES[@]} )) || fail "No DEX files were produced."
for f in "${DEX_FILES[@]}"; do (cd "$BIN" && zip -q "$UNSIGNED" "${f##*/}"); done

printf '[5/5] Signing APK...\n'
SIGNED="$BIN/$APK_NAME-signed.apk"
"$APKSIGNER_BIN" sign --ks "$KEYSTORE" --ks-type JKS --ks-pass pass:android --key-pass pass:android \
    --ks-key-alias androiddebugkey -out "$SIGNED" "$UNSIGNED"
"$APKSIGNER_BIN" verify --verbose --print-certs "$SIGNED" || fail "APK signature verification failed."
printf '\nBUILD SUCCESS\nUnsigned APK: %s\nSigned APK: %s\n' "$UNSIGNED" "$SIGNED"
