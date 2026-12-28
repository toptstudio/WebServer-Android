#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

if [[ -n "${JAVA_HOME:-}" && -d "$JAVA_HOME/bin" ]]; then
    PATH="$JAVA_HOME/bin:$PATH"
    export PATH
fi

fail() { printf 'ERROR: %s\\n' "$1" >&2; exit 1; }
missing_tool() { printf 'ERROR: Missing build tool: %s\\nPurpose: %s\\n' "$1" "$2" >&2; }
missing_file() { printf 'ERROR: Missing required file: %s\\nExpected path: %s\\n' "$1" "$2" >&2; }

version_is_newer() {
    local left="${1%%-*}" right="${2%%-*}"
    local -a left_parts=() right_parts=()
    local count i a b
    IFS=. read -r -a left_parts <<< "$left"
    IFS=. read -r -a right_parts <<< "$right"
    count=${#left_parts[@]}
    (( ${#right_parts[@]} > count )) && count=${#right_parts[@]}
    for ((i = 0; i < count; i++)); do
        a="${left_parts[i]:-0}"
        b="${right_parts[i]:-0}"
        a="${a//[^0-9]/}"
        b="${b//[^0-9]/}"
        [[ -n "$a" ]] || a=0
        [[ -n "$b" ]] || b=0
        if ((10#$a > 10#$b)); then return 0; fi
        if ((10#$a < 10#$b)); then return 1; fi
    done
    return 1
}

SDK_ROOTS=()
for sdk_root in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}" "$HOME/Android/Sdk" "$HOME/Android/sdk" "$HOME/android-sdk" "$HOME/.android/sdk" "${PREFIX:-}/opt/android-sdk" "${PREFIX:-}/share/android-sdk" /usr/lib/android-sdk /opt/android-sdk; do
    [[ -n "$sdk_root" && -d "$sdk_root" ]] || continue
    SDK_ROOTS+=("$sdk_root")
done

latest_sdk_tool() {
    local name="$1" sdk_root candidate version best="" best_version=""
    for sdk_root in "${SDK_ROOTS[@]}"; do
        for candidate in "$sdk_root"/build-tools/*/"$name"; do
            [[ -x "$candidate" ]] || continue
            version="${candidate%/"$name"}"
            version="${version##*/}"
            if [[ -z "$best" ]] || version_is_newer "$version" "$best_version"; then
                best="$candidate"
                best_version="$version"
            fi
        done
    done
    [[ -n "$best" ]] || return 1
    printf '%s\\n' "$best"
}

resolve_android_tool() {
    local name="$1" override="$2" found=""
    if [[ -n "$override" ]]; then
        if [[ -x "$override" ]]; then
            printf '%s\\n' "$override"
            return 0
        fi
        found="$(command -v "$override" 2>/dev/null || true)"
        [[ -n "$found" ]] || return 1
        printf '%s\\n' "$found"
        return 0
    fi

    found="$(command -v "$name" 2>/dev/null || true)"
    if [[ -n "$found" ]]; then
        printf '%s\\n' "$found"
        return 0
    fi

    if [[ -n "${ANDROID_BUILD_TOOLS:-}" && -x "$ANDROID_BUILD_TOOLS/$name" ]]; then
        printf '%s\\n' "$ANDROID_BUILD_TOOLS/$name"
        return 0
    fi

    latest_sdk_tool "$name"
}

find_android_platform_jar() {
    local sdk_root candidate platform_dir version best="" best_version="" requested="${ANDROID_PLATFORM:-}"
    requested="${requested#android-}"
    for sdk_root in "${SDK_ROOTS[@]}"; do
        for candidate in "$sdk_root"/platforms/android-*/android.jar; do
            [[ -s "$candidate" ]] || continue
            platform_dir="${candidate%/android.jar}"
            version="${platform_dir##*/android-}"
            [[ -n "$requested" && "$version" != "$requested" ]] && continue
            if [[ -z "$best" ]] || version_is_newer "$version" "$best_version"; then
                best="$candidate"
                best_version="$version"
            fi
        done
    done
    [[ -n "$best" ]] || return 1
    printf '%s\\n' "$best"
}

ANDROID_JAR_EXPLICIT=0
if [[ -n "${ANDROID_JAR:-}" ]]; then
    ANDROID_JAR_EXPLICIT=1
else
    ANDROID_JAR="$PROJECT_DIR/android.jar"
fi
if ((ANDROID_JAR_EXPLICIT == 0)) && { [[ -n "${ANDROID_PLATFORM:-}" ]] || [[ ! -s "$ANDROID_JAR" ]]; }; then
    SDK_ANDROID_JAR="$(find_android_platform_jar || true)"
    [[ -z "$SDK_ANDROID_JAR" ]] || ANDROID_JAR="$SDK_ANDROID_JAR"
fi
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

AAPT2_BIN="$(resolve_android_tool aapt2 "${AAPT2:-}" || true)"
APKSIGNER_BIN="$(resolve_android_tool apksigner "${APKSIGNER:-}" || true)"

MISSING_TOOLS=0
for tool in javac java keytool zip unzip find sed head; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        case "$tool" in
            javac) purpose="Java compiler from the JDK";;
            java) purpose="Java runtime used to execute R8/D8";;
            keytool) purpose="JDK keystore inspection utility";;
            zip) purpose="ZIP utility used to package DEX files";;
            unzip) purpose="ZIP utility used to extract DEX files";;
            find|sed|head) purpose="standard build-script command";;
        esac
        missing_tool "$tool" "$purpose"
        MISSING_TOOLS=1
    fi
done
[[ -n "$AAPT2_BIN" ]] || { missing_tool aapt2 'Android resource compiler/linker (PATH, ANDROID_BUILD_TOOLS, or Android SDK build-tools)'; MISSING_TOOLS=1; }
[[ -n "$APKSIGNER_BIN" ]] || { missing_tool apksigner 'Android APK signing tool (PATH, ANDROID_BUILD_TOOLS, or Android SDK build-tools)'; MISSING_TOOLS=1; }
((MISSING_TOOLS == 0)) || exit 1

MISSING_FILES=0
[[ -s "$ANDROID_JAR" ]] || { missing_file 'Android SDK platform android.jar' "$ANDROID_JAR (set ANDROID_JAR or ANDROID_SDK_ROOT)"; MISSING_FILES=1; }
[[ -s "$DOCUMENTFILE_JAR" ]] || { missing_file 'AndroidX DocumentFile library classes.jar' "$DOCUMENTFILE_JAR (set DOCUMENTFILE_JAR if stored elsewhere)"; MISSING_FILES=1; }
[[ -s "$R8_JAR" ]] || { missing_file 'R8/D8 compiler JAR (r8.jar)' "$R8_JAR (set R8_JAR if stored elsewhere)"; MISSING_FILES=1; }
[[ -s "$MANIFEST" ]] || { missing_file 'Android manifest' "$MANIFEST"; MISSING_FILES=1; }
[[ -d "$RES_DIR" ]] || { missing_file 'Android resources directory' "$RES_DIR"; MISSING_FILES=1; }
[[ -d "$SRC_DIR" ]] || { missing_file 'Java source directory' "$SRC_DIR"; MISSING_FILES=1; }
[[ -s "$DEBUG_KEYSTORE" ]] || { missing_file 'Android debug signing keystore' "$DEBUG_KEYSTORE (run ./gen-debug-key.sh first)"; MISSING_FILES=1; }
((MISSING_FILES == 0)) || exit 1

keytool -list -storetype JKS -keystore "$DEBUG_KEYSTORE" -storepass "$DEBUG_KEYSTORE_PASS" -alias "$DEBUG_KEY_ALIAS" >/dev/null 2>&1 || fail "Debug keystore is invalid or missing alias '$DEBUG_KEY_ALIAS': $DEBUG_KEYSTORE. Run ./gen-debug-key.sh to replace it."

LOCAL_JARS=()
for jar_file in "$PROJECT_DIR"/*.jar; do
    [[ -f "$jar_file" ]] || continue
    [[ "$jar_file" == "$ANDROID_JAR" || "$jar_file" == "$R8_JAR" ]] || LOCAL_JARS+=("$jar_file")
done
JAVA_CLASSPATH="$ANDROID_JAR:$DOCUMENTFILE_JAR"
D8_CLASSPATH_ARGS=()
D8_PROGRAM_JARS=("$DOCUMENTFILE_JAR")
for jar_file in "${LOCAL_JARS[@]}"; do
    JAVA_CLASSPATH="$JAVA_CLASSPATH:$jar_file"
    D8_CLASSPATH_ARGS+=(--classpath "$jar_file")
    D8_PROGRAM_JARS+=("$jar_file")
done

APK_VERSION="$(sed -n 's/.*android:versionName="\\([^"]*\\)".*/\\1/p' "$MANIFEST" | head -n 1)"
APK_NAME="${APK_NAME:-WebServer-Android-${APK_VERSION:-app}}"
[[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail 'APK_NAME may contain only letters, numbers, dots, underscores, and hyphens.'

rm -rf "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"

printf '[1/5] Compiling Android resources...\\n'
"$AAPT2_BIN" compile -o "$GEN_DIR/compiled.zip" --dir "$RES_DIR"
"$AAPT2_BIN" link -I "$ANDROID_JAR" --manifest "$MANIFEST" --java "$GEN_DIR" -o "$BIN_DIR/resources.apk" "$GEN_DIR/compiled.zip"

OLD_R="$(find "$SRC_DIR" -type f -name R.java -print -quit || true)"
[[ -z "$OLD_R" ]] || rm -f "$OLD_R"

printf '[2/5] Compiling Java sources...\\n'
JAVA_SOURCES=()
while IFS= read -r -d '' source_file; do JAVA_SOURCES+=("$source_file"); done < <(find "$SRC_DIR" "$GEN_DIR" -type f -name '*.java' -print0)
(( ${#JAVA_SOURCES[@]} > 0 )) || fail 'No Java source files were found.'
javac -d "$OBJ_DIR" -classpath "$JAVA_CLASSPATH" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "${JAVA_SOURCES[@]}"

printf '[3/5] Dexing with R8/D8...\\n'
DEX_JAR="$GEN_DIR/classes.jar"
CLASS_FILES=()
while IFS= read -r -d '' class_file; do CLASS_FILES+=("$class_file"); done < <(find "$OBJ_DIR" -type f -name '*.class' -print0)
(( ${#CLASS_FILES[@]} > 0 )) || fail 'Java compilation produced no class files.'
java -Xmx"${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.D8 --lib "$ANDROID_JAR" --min-api 21 --classpath "$ANDROID_JAR" --classpath "$DOCUMENTFILE_JAR" "${D8_CLASSPATH_ARGS[@]}" --output "$DEX_JAR" "${CLASS_FILES[@]}" "${D8_PROGRAM_JARS[@]}"

printf '[4/5] Packaging unsigned APK...\\n'
UNSIGNED_APK="$BIN_DIR/${APK_NAME}-unsigned.apk"
cp "$BIN_DIR/resources.apk" "$UNSIGNED_APK"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN_DIR" >/dev/null
shopt -s nullglob
DEX_FILES=("$BIN_DIR"/*.dex)
shopt -u nullglob
(( ${#DEX_FILES[@]} > 0 )) || fail 'D8 did not produce any DEX files.'
for dex_file in "${DEX_FILES[@]}"; do
    (cd "$BIN_DIR" && zip -q "$UNSIGNED_APK" "${dex_file##*/}")
done

printf '[5/5] Signing APK with the project-local Android debug keystore...\\n'
SIGNED_APK="$BIN_DIR/${APK_NAME}-signed.apk"
"$APKSIGNER_BIN" sign --ks "$DEBUG_KEYSTORE" --ks-type JKS --ks-pass "pass:$DEBUG_KEYSTORE_PASS" --key-pass "pass:$DEBUG_KEY_PASS" --ks-key-alias "$DEBUG_KEY_ALIAS" -out "$SIGNED_APK" "$UNSIGNED_APK"
"$APKSIGNER_BIN" verify --verbose --print-certs "$SIGNED_APK" || fail 'APK signature verification failed.'
printf '\\nBUILD SUCCESS\\nUnsigned APK: %s\\nSigned APK: %s\\nDebug keystore: %s\\n' "$UNSIGNED_APK" "$SIGNED_APK" "$DEBUG_KEYSTORE"
