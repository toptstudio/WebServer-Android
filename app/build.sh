#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "\${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd -- "$SCRIPT_DIR/.." && pwd)"
ANDROID_JAR="\${ANDROID_JAR:-$PROJECT_DIR/android.jar}"
DOCUMENTFILE_JAR="\${DOCUMENTFILE_JAR:-$PROJECT_DIR/documentfile/classes.jar}"
R8_JAR="\${R8_JAR:-$PROJECT_DIR/r8.jar}"
RES_DIR="$PROJECT_DIR/res"
MANIFEST="$PROJECT_DIR/AndroidManifest.xml"
SRC_DIR="$PROJECT_DIR/src"
GEN_DIR="$PROJECT_DIR/gen"
OBJ_DIR="$PROJECT_DIR/obj"
BIN_DIR="$PROJECT_DIR/bin"
DEBUG_KEYSTORE="$SCRIPT_DIR/debug.keystore"
DEBUG_KEY_ALIAS="androiddebugkey"
DEBUG_KEYSTORE_PASS="android"
DEBUG_KEY_PASS="android"

fail() { printf 'ERROR: %s\n' "$1" >&2; exit 1; }

MISSING_TOOLS=()
for tool in aapt2 javac java keytool apksigner zip unzip find sed head sort; do
    command -v "$tool" >/dev/null 2>&1 || MISSING_TOOLS+=("$tool")
done
if ((\${#MISSING_TOOLS[@]})); then
    printf 'ERROR: Required build tools are missing: %s\n' "\${MISSING_TOOLS[*]}" >&2
    exit 1
fi

MISSING_FILES=()
for file in "$ANDROID_JAR" "$DOCUMENTFILE_JAR" "$R8_JAR" "$MANIFEST"; do
    [[ -s "$file" ]] || MISSING_FILES+=("$file")
done
for dir in "$RES_DIR" "$SRC_DIR"; do
    [[ -d "$dir" ]] || MISSING_FILES+=("$dir/")
done
if ((\${#MISSING_FILES[@]})); then
    printf 'ERROR: Required project files are missing:\n' >&2
    printf '  %s\n' "\${MISSING_FILES[@]}" >&2
    exit 1
fi

LOCAL_JARS=()
while IFS= read -r -d '' jar_file; do
    [[ "$jar_file" == "$ANDROID_JAR" || "$jar_file" == "$R8_JAR" ]] || LOCAL_JARS+=("$jar_file")
done < <(find "$PROJECT_DIR" -maxdepth 1 -type f -name '*.jar' -print0)
JAVA_CLASSPATH="$ANDROID_JAR:$DOCUMENTFILE_JAR"
D8_CLASSPATH_ARGS=()
D8_PROGRAM_JARS=("$DOCUMENTFILE_JAR")
for jar_file in "\${LOCAL_JARS[@]}"; do
    JAVA_CLASSPATH="$JAVA_CLASSPATH:$jar_file"
    D8_CLASSPATH_ARGS+=(--classpath "$jar_file")
    D8_PROGRAM_JARS+=("$jar_file")
done

APK_VERSION="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$MANIFEST" | head -n 1)"
APK_NAME="\${APK_NAME:-WebServer-Android-\${APK_VERSION:-app}}"
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail 'APK_NAME may contain only letters, numbers, dots, underscores, and hyphens.'

rm -rf "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"

printf '[1/5] Compiling Android resources...\n'
aapt2 compile -o "$GEN_DIR/compiled.zip" --dir "$RES_DIR"
aapt2 link -I "$ANDROID_JAR" --manifest "$MANIFEST" --java "$GEN_DIR" -o "$BIN_DIR/resources.apk" "$GEN_DIR/compiled.zip"

OLD_R="$(find "$SRC_DIR" -type f -name R.java -print -quit || true)"
[[ -z "$OLD_R" ]] || rm -f "$OLD_R"

printf '[2/5] Compiling Java sources...\n'
mapfile -d '' JAVA_SOURCES < <(find "$SRC_DIR" "$GEN_DIR" -type f -name '*.java' -print0)
(("\${#JAVA_SOURCES[@]}")) || fail 'No Java source files were found.'
javac -d "$OBJ_DIR" -classpath "$JAVA_CLASSPATH" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "\${JAVA_SOURCES[@]}"

printf '[3/5] Dexing with R8/D8...\n'
DEX_JAR="$GEN_DIR/classes.jar"
mapfile -d '' CLASS_FILES < <(find "$OBJ_DIR" -type f -name '*.class' -print0)
(("\${#CLASS_FILES[@]}")) || fail 'Java compilation produced no class files.'
java -Xmx"\${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" --classpath "$DOCUMENTFILE_JAR" "\${D8_CLASSPATH_ARGS[@]}" --output "$DEX_JAR" "\${CLASS_FILES[@]}" "\${D8_PROGRAM_JARS[@]}"

printf '[4/5] Packaging unsigned APK...\n'
UNSIGNED_APK="$BIN_DIR/\${APK_NAME}-unsigned.apk"
cp "$BIN_DIR/resources.apk" "$UNSIGNED_APK"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN_DIR" >/dev/null
mapfile -t DEX_FILES < <(find "$BIN_DIR" -maxdepth 1 -type f -name '*.dex' -print | sort -V)
(("\${#DEX_FILES[@]}")) || fail 'D8 did not produce any DEX files.'
for dex_file in "\${DEX_FILES[@]}"; do
    (cd "$BIN_DIR" && zip -q "$UNSIGNED_APK" "$(basename "$dex_file")")
done

printf '[5/5] Signing APK with the project-local Android debug keystore...\n'
if [[ ! -s "$DEBUG_KEYSTORE" ]]; then
    umask 077
    keytool -genkeypair -noprompt -keystore "$DEBUG_KEYSTORE" -storetype JKS -storepass "$DEBUG_KEYSTORE_PASS" -alias "$DEBUG_KEY_ALIAS" -keypass "$DEBUG_KEY_PASS" -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US' >/dev/null
    chmod 600 "$DEBUG_KEYSTORE"
fi
keytool -list -storetype JKS -keystore "$DEBUG_KEYSTORE" -storepass "$DEBUG_KEYSTORE_PASS" -alias "$DEBUG_KEY_ALIAS" >/dev/null || fail 'debug.keystore is invalid or does not contain androiddebugkey.'
SIGNED_APK="$BIN_DIR/\${APK_NAME}-signed.apk"
apksigner sign --ks "$DEBUG_KEYSTORE" --ks-type JKS --ks-pass "pass:$DEBUG_KEYSTORE_PASS" --key-pass "pass:$DEBUG_KEY_PASS" --ks-key-alias "$DEBUG_KEY_ALIAS" -out "$SIGNED_APK" "$UNSIGNED_APK"
apksigner verify --verbose --print-certs "$SIGNED_APK" || fail 'APK signature verification failed.'
printf '\nBUILD SUCCESS\nUnsigned APK: %s\nSigned APK: %s\nDebug keystore: %s\n' "$UNSIGNED_APK" "$SIGNED_APK" "$DEBUG_KEYSTORE"
