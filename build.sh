#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_JAR="${ANDROID_JAR:-$PROJECT_DIR/android.jar}"
DOCUMENTFILE_JAR="${DOCUMENTFILE_JAR:-$PROJECT_DIR/documentfile/classes.jar}"
R8_JAR="${R8_JAR:-$PROJECT_DIR/r8.jar}"
JSCH_JAR="${JSCH_JAR:-$PROJECT_DIR/jsch-2.28.2.jar}"
RES_DIR="$PROJECT_DIR/res"
MANIFEST="$PROJECT_DIR/AndroidManifest.xml"
SRC_DIR="$PROJECT_DIR/src"
GEN_DIR="$PROJECT_DIR/gen"
OBJ_DIR="$PROJECT_DIR/obj"
BIN_DIR="$PROJECT_DIR/bin"

missing_tool() {
    echo "ERROR: '$1' was not found on PATH. $2" >&2
    exit 1
}

command -v aapt2 >/dev/null 2>&1 || missing_tool aapt2 "Install Android SDK Build Tools."
command -v javac >/dev/null 2>&1 || missing_tool javac "Install a Java JDK."
command -v java >/dev/null 2>&1 || missing_tool java "Install a Java runtime."
command -v zip >/dev/null 2>&1 || missing_tool zip "Install the zip utility."
command -v unzip >/dev/null 2>&1 || missing_tool unzip "Install the unzip utility."

for file in "$ANDROID_JAR" "$DOCUMENTFILE_JAR" "$R8_JAR" "$JSCH_JAR"; do
    if [ ! -f "$file" ]; then
        echo "ERROR: Required build dependency not found: $file" >&2
        echo "Set ANDROID_JAR, DOCUMENTFILE_JAR, R8_JAR, and JSCH_JAR to local dependency files or place them at the default project paths." >&2
        exit 1
    fi
done

SIGN_KEYSTORE="${SIGNING_KEYSTORE:-}"
SIGN_KEY_ALIAS="${SIGNING_KEY_ALIAS:-server}"
if [ -n "$SIGN_KEYSTORE" ]; then
    command -v apksigner >/dev/null 2>&1 || missing_tool apksigner "Install Android SDK Build Tools."
    [ -f "$SIGN_KEYSTORE" ] || { echo "ERROR: SIGNING_KEYSTORE does not exist: $SIGN_KEYSTORE" >&2; exit 1; }
    [ -n "${SIGNING_STORE_PASSWORD:-}" ] || { echo "ERROR: Set SIGNING_STORE_PASSWORD in your shell environment." >&2; exit 1; }
    if [ -z "${SIGNING_KEY_PASSWORD:-}" ]; then
        export SIGNING_KEY_PASSWORD="$SIGNING_STORE_PASSWORD"
    fi
    export SIGNING_STORE_PASSWORD SIGNING_KEY_PASSWORD
fi

echo "Build tools and libraries found."
rm -rf "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$BIN_DIR"

echo "Compiling Android resources..."
aapt2 compile -o "$GEN_DIR/compiled.zip" --dir "$RES_DIR"
aapt2 link -I "$ANDROID_JAR" --manifest "$MANIFEST" --java "$GEN_DIR" \
    -o "$BIN_DIR/resources.apk" "$GEN_DIR/compiled.zip"

OLD_R="$(find "$SRC_DIR" -name R.java -print -quit || true)"
[ -z "$OLD_R" ] || rm -f "$OLD_R"

echo "Compiling Java sources..."
mapfile -d '' JAVA_SOURCES < <(find "$SRC_DIR" "$GEN_DIR" -name '*.java' -print0)
javac -d "$OBJ_DIR" \
    -classpath "$ANDROID_JAR:$DOCUMENTFILE_JAR:$JSCH_JAR" \
    -source 1.8 -target 1.8 -Xlint:-options \
    -encoding UTF-8 \
    "${JAVA_SOURCES[@]}"

echo "Dexing with R8/D8..."
DEX_JAR="$GEN_DIR/classes.jar"
D8_MAX_HEAP="${D8_MAX_HEAP:-2048m}"
mapfile -d '' CLASS_FILES < <(find "$OBJ_DIR" -name '*.class' -print0)
java -Xmx"$D8_MAX_HEAP" -cp "$R8_JAR" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" \
    --min-api 21 \
    --classpath "$ANDROID_JAR" \
    --classpath "$DOCUMENTFILE_JAR" \
    --classpath "$JSCH_JAR" \
    --output "$DEX_JAR" \
    "${CLASS_FILES[@]}" \
    "$DOCUMENTFILE_JAR" \
    "$JSCH_JAR"

echo "Packaging unsigned APK..."
UNSIGNED_APK="$BIN_DIR/app-unsigned.apk"
cp "$BIN_DIR/resources.apk" "$UNSIGNED_APK"
unzip -o "$DEX_JAR" '*.dex' -d "$BIN_DIR" >/dev/null
shopt -s nullglob
DEX_FILES=("$BIN_DIR"/*.dex)
[ "${#DEX_FILES[@]}" -gt 0 ] || { echo "ERROR: D8 produced no .dex files." >&2; exit 1; }
(
    cd "$BIN_DIR"
    for dex_file in *.dex; do
        zip -q app-unsigned.apk "$dex_file"
    done
)

echo "Unsigned APK: $UNSIGNED_APK"

if [ -n "$SIGN_KEYSTORE" ]; then
    SIGNED_APK="$BIN_DIR/app-release.apk"
    echo "Signing APK with the externally supplied keystore..."
    apksigner sign --ks "$SIGN_KEYSTORE" --ks-type PKCS12 \
        --ks-pass env:SIGNING_STORE_PASSWORD \
        --key-pass env:SIGNING_KEY_PASSWORD \
        --ks-key-alias "$SIGN_KEY_ALIAS" \
        --out "$SIGNED_APK" "$UNSIGNED_APK"
    echo "Signed APK: $SIGNED_APK"

    TARGET="/sdcard"
    [ -d "$TARGET" ] && [ -w "$TARGET" ] || TARGET="/storage/emulated/0"
    if [ -d "$TARGET" ] && [ -w "$TARGET" ]; then
        cp "$SIGNED_APK" "$TARGET/app-release.apk"
        echo "Copied signed APK to $TARGET/app-release.apk"
    fi
else
    echo "Signing skipped: no SIGNING_KEYSTORE was supplied."
    echo "Set SIGNING_KEYSTORE, SIGNING_KEY_ALIAS, and SIGNING_STORE_PASSWORD to sign with your own private key."
fi
