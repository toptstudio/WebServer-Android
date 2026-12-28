#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
[[ -z "${JAVA_HOME:-}" ]] || PATH="$JAVA_HOME/bin:$PATH"
export PATH
resolve_path() { case "$1" in /*) printf "%s\\n" "$1";; *) printf "%s/%s\\n" "$PWD" "$1";; esac; }
ANDROID_JAR="${ANDROID_JAR:-$ROOT/android.jar}"
DOCUMENTFILE_JAR="${DOCUMENTFILE_JAR:-$ROOT/documentfile/classes.jar}"
R8_JAR="${R8_JAR:-$ROOT/r8.jar}"
ANDROID_JAR="$(resolve_path "$ANDROID_JAR")"
DOCUMENTFILE_JAR="$(resolve_path "$DOCUMENTFILE_JAR")"
R8_JAR="$(resolve_path "$R8_JAR")"
cd "$ROOT"
fail() { printf 'ERROR: %s\n' "$1" >&2; exit 1; }
missing_tool() { printf "ERROR: '%s' was not found on PATH. %s\n" "$1" "$2" >&2; exit 1; }
KEY="$ROOT/debug.keystore"; A2="${AAPT2:-aapt2}"; AS="${APKSIGNER:-apksigner}"
command -v "$A2" >/dev/null 2>&1 || missing_tool "$A2" "Install aapt2 or set AAPT2."
command -v "$AS" >/dev/null 2>&1 || missing_tool "$AS" "Install apksigner or set APKSIGNER."
command -v javac >/dev/null 2>&1 || missing_tool javac "Install a JDK."; command -v java >/dev/null 2>&1 || missing_tool java "Install a Java runtime."; command -v keytool >/dev/null 2>&1 || missing_tool keytool "Install a JDK."
command -v zip >/dev/null 2>&1 || missing_tool zip "Install zip."; command -v unzip >/dev/null 2>&1 || missing_tool unzip "Install unzip."; command -v find >/dev/null 2>&1 || missing_tool find "Install find."
A2="$(command -v "$A2")"; AS="$(command -v "$AS")"
for f in "$ANDROID_JAR" "$DOCUMENTFILE_JAR" "$R8_JAR" "$ROOT/proguard-rules.pro"; do [[ -s "$f" ]] || { printf 'ERROR: Required JAR missing or empty: %s\n' "$f" >&2; printf 'Set ANDROID_JAR, DOCUMENTFILE_JAR, and R8_JAR or put the JARs at their default paths under %s.\n' "$ROOT" >&2; exit 1; }; done
[[ -s "$ROOT/AndroidManifest.xml" ]] || fail "Required project file missing or empty: $ROOT/AndroidManifest.xml"
for d in "$ROOT/res" "$ROOT/src"; do [[ -d "$d" ]] || fail "Required project directory missing: $d"; done
keytool -list -storetype JKS -keystore "$KEY" -storepass android -alias androiddebugkey >/dev/null 2>&1 || fail "Invalid debug keystore or missing alias 'androiddebugkey': $KEY. Run ./gen-debug-key.sh."
APK_NAME="${APK_NAME:-WebServer-Android}"; [[ "$APK_NAME" =~ ^[A-Za-z0-9._-]+$ ]] || fail "Invalid APK_NAME: use letters, numbers, dots, underscores, or hyphens."
G="$ROOT/gen"; O="$ROOT/obj"; B="$ROOT/bin"; rm -rf "$G" "$O" "$B"; mkdir -p "$G" "$O" "$B"
printf '[1/5] Compiling resources...\n'; "$A2" compile -o "$G/compiled.zip" --dir "$ROOT/res"
"$A2" link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --java "$G" -o "$B/resources.apk" "$G/compiled.zip"
OLD_R="$(find "$ROOT/src" -type f -name R.java -print -quit || true)"; [[ -z "$OLD_R" ]] || rm -f "$OLD_R"
printf '[2/5] Compiling Java sources...\n'
JS=(); while IFS= read -r -d '' f; do JS+=("$f"); done < <(find "$ROOT/src" "$G" -type f -name '*.java' -print0)
(( ${#JS[@]} )) || fail "No Java source files found."
javac -d "$O" -classpath "$ANDROID_JAR:$DOCUMENTFILE_JAR" -source 1.8 -target 1.8 -Xlint:-options -encoding UTF-8 "${JS[@]}"
printf '[3/5] Converting classes to DEX...\n'
CF=(); while IFS= read -r -d '' f; do CF+=("$f"); done < <(find "$O" -type f -name '*.class' -print0)
(( ${#CF[@]} )) || fail "Java compilation produced no class files."
DEX="$G/dex"; mkdir -p "$DEX"; : > "$G/removed-code.txt"; R8_CONFIG="$ROOT/proguard-rules.pro"; java -Xmx"${D8_MAX_HEAP:-1024m}" -cp "$R8_JAR" com.android.tools.r8.R8 --release --lib "$ANDROID_JAR" --min-api 21 --classpath "$DOCUMENTFILE_JAR" --pg-conf "$R8_CONFIG" --output "$DEX" "${CF[@]}" "$DOCUMENTFILE_JAR"
printf '[4/5] Packaging unsigned APK...\n'
U="$B/$APK_NAME-unsigned.apk"; cp "$B/resources.apk" "$U"
shopt -s nullglob; DEX_FILES=("$DEX"/*.dex); shopt -u nullglob; (( ${#DEX_FILES[@]} )) || fail "R8 produced no DEX files."
for f in "${DEX_FILES[@]}"; do (cd "$B" && zip -q "$U" -j "$f"); done
printf '[5/5] Signing APK...\n'
S="$B/$APK_NAME-signed.apk"; "$AS" sign --ks "$KEY" --ks-type JKS --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey -out "$S" "$U"
"$AS" verify --verbose --print-certs "$S" || fail "APK signature verification failed."
printf '\nBUILD SUCCESS\nUnsigned APK: %s\nSigned APK: %s\n' "$U" "$S"
