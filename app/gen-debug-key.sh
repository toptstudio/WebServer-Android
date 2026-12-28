#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
KEYSTORE="$SCRIPT_DIR/debug.keystore"
TEMP_KEYSTORE="$SCRIPT_DIR/.debug.keystore.tmp.$$"
KEY_ALIAS="androiddebugkey"
KEYSTORE_PASS="android"
KEY_PASS="android"

fail() { printf 'ERROR: %s\\n' "$1" >&2; exit 1; }

command -v keytool >/dev/null 2>&1 || fail 'Missing required tool: keytool (provided by the Java JDK).'

if [[ -e "$KEYSTORE" ]]; then
    [[ -s "$KEYSTORE" ]] || fail "An empty debug.keystore already exists: $KEYSTORE"
    keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" >/dev/null 2>&1 \\
        || fail "Existing debug.keystore is invalid or does not contain alias '$KEY_ALIAS'. It was not modified."
    printf 'Android debug keystore already exists and is valid: %s\\n' "$KEYSTORE"
    printf 'Alias: %s\\n' "$KEY_ALIAS"
    exit 0
fi

umask 077
trap 'rm -f "$TEMP_KEYSTORE"' EXIT

printf 'Generating Android debug keystore...\\n'
keytool -genkeypair -noprompt \\
    -keystore "$TEMP_KEYSTORE" \\
    -storetype JKS \\
    -storepass "$KEYSTORE_PASS" \\
    -alias "$KEY_ALIAS" \\
    -keypass "$KEY_PASS" \\
    -keyalg RSA \\
    -keysize 2048 \\
    -validity 10000 \\
    -dname 'CN=Android Debug,O=Android,C=US' >/dev/null

keytool -list -storetype JKS -keystore "$TEMP_KEYSTORE" \\
    -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" >/dev/null \\
    || fail 'The generated debug keystore failed validation.'

chmod 600 "$TEMP_KEYSTORE"
mv -- "$TEMP_KEYSTORE" "$KEYSTORE"
trap - EXIT

printf 'Android debug keystore generated and verified: %s\\n' "$KEYSTORE"
printf 'Alias: %s\\n' "$KEY_ALIAS"
printf 'Certificate: CN=Android Debug, O=Android, C=US\\n'
printf 'You can now run: ./build.sh\\n'
