#!/usr/bin/env bash
set -Eeuo pipefail
DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
KEYSTORE="$DIR/debug.keystore"; ALIAS=androiddebugkey; PASS=android
fail() { printf 'ERROR: %s\\n' "$1" >&2; exit 1; }

command -v keytool >/dev/null 2>&1 || fail 'Missing required JDK tool: keytool.'
if [[ -e "$KEYSTORE" || -L "$KEYSTORE" ]]; then
    [[ -f "$KEYSTORE" ]] || fail "Keystore path is not a regular file: $KEYSTORE"
    if [[ -s "$KEYSTORE" ]] && keytool -list -storetype JKS -keystore "$KEYSTORE" -storepass "$PASS" -alias "$ALIAS" >/dev/null 2>&1; then
        printf 'Valid Android debug keystore already exists: %s\\nAlias: %s\\n' "$KEYSTORE" "$ALIAS"
        exit 0
    fi
    printf 'ERROR: Invalid or incomplete debug keystore: %s\\nReplacing it.\\n' "$KEYSTORE" >&2
    rm -f -- "$KEYSTORE" || fail "Could not remove invalid keystore: $KEYSTORE"
fi

umask 077
TEMP_KEY="$KEYSTORE.tmp.$$.$RANDOM"
[[ ! -e "$TEMP_KEY" && ! -L "$TEMP_KEY" ]] || fail "Temporary keystore path already exists: $TEMP_KEY"
trap 'rm -f -- "$TEMP_KEY"' EXIT
printf 'Generating Android debug keystore...\\n'
keytool -genkeypair -noprompt -keystore "$TEMP_KEY" -storetype JKS -storepass "$PASS" \
    -alias "$ALIAS" -keypass "$PASS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname 'CN=Android Debug,O=Android,C=US' >/dev/null
keytool -list -storetype JKS -keystore "$TEMP_KEY" -storepass "$PASS" -alias "$ALIAS" >/dev/null ||
    fail 'Generated debug keystore failed validation.'
chmod 600 "$TEMP_KEY"; mv -f -- "$TEMP_KEY" "$KEYSTORE"; trap - EXIT
printf 'Verified debug keystore: %s\\nAlias: %s\\nCertificate: CN=Android Debug, O=Android, C=US\\nBuild with: ./build.sh\\n' "$KEYSTORE" "$ALIAS"
