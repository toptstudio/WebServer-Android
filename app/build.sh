#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd -- "$SCRIPT_DIR/.." && pwd)"
ANDROID_JAR="${ANDROID_JAR:-$PROJECT_DIR/android.jar}"
DOCUMENTFILE_JAR="${DOCUMENTFILE_JAR:-$PROJECT_DIR/documentfile/classes.jar}"
R8_JAR="${R8_JAR:-$PROJECT_DIR/r8.jar}"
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
missing_tool() { printf 'ERROR: Missing build tool: %s\nPurpose: %s\n' "$1" "$2" >&2; }
missing_file() { printf 'ERROR: Missing required file: %s\nExpected path: %s\n' "$1" "$2" >&2; }

MISSING_TOOLS=0
for tool in aapt2 javac java keytool apksigner zip unzip find sed head sort; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        case "$tool" in
            aapt2) purpose="Android resource compiler/linker";;
            javac) purpose="Java compiler from the JDK";;
            java) purpose="Java runtime used to execute R8/D8";;
            keytool) purpose="JDK keystore inspection utility";;
            apksigner) purpose="Android APK signing and verification tool";;
            zip) purpose="ZIP utility used to package DEX files";;
            unzip) purpose="ZIP utility used to extract DEX files";;
            find|sed|head|sort) purpose="standard build-script command";;
        esac
        missing_tool "$tool" "$purpose"
        MISSING_TOOLS=1
    fi
done
((MISSING_TOOLS == 0)) || exit 1

MISSING_FILES=0
[[ -s "$ANDROID_JAR" ]] || { missing_file "Android SDK platform android.jar" "$ANDROID_JAR"; MISSING_FILES=1; }
[[ -s "$DOCUMENTFILE_JAR" ]] || { missing_file "AndroidX DocumentFile library classes.jar" "$DOCUMENTFILE_JAR"; MISSING_FILES=1; }
[[ -s "$R8_JAR" ]] || { missing_file "R8/D8 compiler JAR (r8.jar)" "$R8_JAR"; MISSING_FILES=1; }
[[ -s "$MANIFEST" ]] || { missing_file "Android manifest" "$MANIFEST"; MISSING_FILES=1; }
[[ -d "$RES_DIR" ]] || { missing_file "Android resources directory" "$RES_DIR"; MISSING_FILES=1; }
[[ -d "$SRC_DIR" ]] || { missing_file "Java source directory" "$SRC_DIR"; MISSING_FILES=1; }
[[ -s "$DEBUG_KEYSTORE" ]] || { missing_file "Existing Android debug signing keystore (generation is disabled)" "$DEBUG_KEYSTORE"; MISSING_FILES=1; }
((MISSING_FILES == 0)) || exit 1
keytool -list -storetype JKS -keystore "$DEBUG_KEYSTORE" -storepass "$DEBUG_KEYSTORE_PASS" -alias "$DEBUG_KEY_ALIAS" >/dev/null 2>&1 || fail "Existing debug keystore is invalid or missing alias '$DEBUG_KEY_ALIAS': $DEBUG_KEYSTORE"

LOCAL_JARS=()
while IFS= read -r -d '' jar_file; do
    [[ "$jar_file" == "$ANDROID_JAR" || "$jar_file" == "$R8_JAR" ]] || LOCAL_JARS+=("$jar_file")
done < <(find "$PROJECT_DIR" -maxdepth 1 -type f -name '*.jar' -print0)
JAVA_CLASSPATH="$ANDROID_JAR:$DOCUMENTFILE_JAR"
D8_CLASSPATH_ARGS=()
D8_PROGRAM_JARS=("$DOCUMENTFILE_JAR")
for jar_file in "${LOCAL_JARS[@]}"; do
    JAVA_CLASSPATH="$JAVA_CLASSPATH:$jar_file"
    D8_CLASSPATH_ARGS+=(--classpath "$jar_file")
    D8_PROGRAM_JARS+=("$jar_file")
done

APK_VERSION="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$MANIFEST" | head -n 1)"
APK_NAME="${APK_NAME:-WebServer-Android-${APK_VERSION:-app}}"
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
(("${#JAVA_SOURCES[@]}")) || fail 'No Java source files were found.'
javac -d "$OBJ_DIR" -classpath "$JAVA_CLASSPATH" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "${JAVA_SOURCES[@]}"

printf '[3/5] Dexing with R8/D8...\n'
DEX_JAR="$GEN_DIR/classes.jar"
mapfile -d '' CLASS_FILES < <(find "$OBJ_DIR" -type f -name '*.class' -print0)
(("${#CLASS_FILES[@]}")) || fail 'Java compilation produced no class files.'
java -Xmx"${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" --classpath "$DOCUMENTFILE_JAR" "${D8_CLASSPATH_ARGS[@]}" --output "$DEX_JAR" "${CLASS_FILES[@]}" "${D8_PROGRAM_JARS[@]}"

printf '[4/5] Packaging unsigned APK...\n'
UNSIGNED_APK="$BIN_DIR/${APK_NAME}-unsigned.apk"
cp "$BIN_DIR/resources.apk" "$UNSIGNED_APK"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN_DIR" >/dev/null
mapfile -t DEX_FILES < <(find "$BIN_DIR" -maxdepth 1 -type f -name '*.dex' -print | sort -V)
(("${#DEX_FILES[@]}")) || fail 'D8 did not produce any DEX files.'
for dex_file in "${DEX_FILES[@]}"; do
    (cd "$BIN_DIR" && zip -q "$UNSIGNED_APK" "$(basename "$dex_file")")
done

printf '[5/5] Signing APK with the existing project-local Android debug keystore...\n'
SIGNED_APK="$BIN_DIR/${APK_NAME}-signed.apk"
apksigner sign --ks "$DEBUG_KEYSTORE" --ks-type JKS --ks-pass "pass:$DEBUG_KEYSTORE_PASS" --key-pass "pass:$DEBUG_KEY_PASS" --ks-key-alias "$DEBUG_KEY_ALIAS" -out "$SIGNED_APK" "$UNSIGNED_APK"
apksigner verify --verbose --print-certs "$SIGNED_APK" || fail 'APK signature verification failed.'
printf '\nBUILD SUCCESS\nUnsigned APK: %s\nSigned APK: %s\nDebug keystore: %s\n' "$UNSIGNED_APK" "$SIGNED_APK" "$DEBUG_KEYSTORE"
