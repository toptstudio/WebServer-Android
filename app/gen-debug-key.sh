#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
KEYSTORE="$SCRIPT_DIR/debug.keystore"
KEY_ALIAS="androiddebugkey"
KEYSTORE_PASS="android"
KEY_PASS="android"

fail() { printf 'ERROR: %s\\n' "$1" >&2; exit 1; }

command -v keytool >/dev/null 2>&1 || fail 'Missing required tool: keytool (provided by the Java JDK).'
command -v mktemp >/dev/null 2>&1 || fail 'Missing required tool: mktemp (required for safe temporary keystore creation).'

if [[ -e "$KEYSTORE" || -L "$KEYSTORE" ]]; then
    [[ -f "$KEYSTORE" ]] || fail "The existing keystore path is not a regular file: $KEYSTORE"

    if [[ -s "$KEYSTORE" ]] && keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" >/dev/null 2>&1; then
        printf 'Android debug keystore already exists and is valid: %s\\n' "$KEYSTORE"
        printf 'Alias: %s\\n' "$KEY_ALIAS"
        exit 0
    fi

    printf 'ERROR: Existing debug keystore is invalid, empty, or missing alias "%s": %s\\n' "$KEY_ALIAS" "$KEYSTORE" >&2
    printf 'Removing the invalid keystore and generating a replacement.\\n' >&2
    rm -f "$KEYSTORE" || fail "Could not remove the invalid keystore: $KEYSTORE"
fi

umask 077
TEMP_DIR="$(mktemp -d "$SCRIPT_DIR/.debug-keystore.XXXXXX")" || fail "Could not create a temporary directory in: $SCRIPT_DIR"
TEMP_KEYSTORE="$TEMP_DIR/debug.keystore"
trap 'rm -rf "$TEMP_DIR"' EXIT

printf 'Generating Android debug keystore...\\n'
keytool -genkeypair -noprompt -keystore "$TEMP_KEYSTORE" -storetype JKS -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" -keypass "$KEY_PASS" -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US' >/dev/null
keytool -list -storetype JKS -keystore "$TEMP_KEYSTORE" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS" >/dev/null || fail 'The generated debug keystore failed validation.'
chmod 600 "$TEMP_KEYSTORE"
mv -f "$TEMP_KEYSTORE" "$KEYSTORE"
rmdir "$TEMP_DIR"
trap - EXIT

printf 'Android debug keystore generated and verified: %s\\n' "$KEYSTORE"
printf 'Alias: %s\\n' "$KEY_ALIAS"
printf 'Certificate: CN=Android Debug, O=Android, C=US\\n'
printf 'You can now run: ./build.sh\\n'
