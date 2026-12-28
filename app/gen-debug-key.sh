#!/usr/bin/env bash
set -Eeuo pipefail
DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"; K="$DIR/debug.keystore"; A=androiddebugkey; P=android
fail() { printf 'ERROR: %s\n' "$1" >&2; exit 1; }
valid_key() { keytool -list -storetype JKS -keystore "$1" -storepass "$P" -alias "$A" >/dev/null 2>&1; }
command -v keytool >/dev/null 2>&1 || fail 'Missing required JDK tool: keytool.'
if [[ -e "$K" || -L "$K" ]]; then
    [[ -f "$K" ]] || fail "Keystore path is not a regular file: $K"
    if [[ -s "$K" ]] && valid_key "$K"; then printf 'Valid Android debug keystore already exists: %s\nAlias: %s\n' "$K" "$A"; exit 0; fi
    printf 'ERROR: Invalid or incomplete debug keystore: %s\nReplacing it.\n' "$K" >&2
    rm -f -- "$K" || fail "Could not remove invalid keystore: $K"
fi
umask 077; T="$K.tmp.$$.$RANDOM"; [[ ! -e "$T" && ! -L "$T" ]] || fail "Temporary keystore path already exists: $T"
trap 'rm -f -- "$T"' EXIT; printf 'Generating Android debug keystore...\n'
keytool -genkeypair -noprompt -keystore "$T" -storetype JKS -storepass "$P" -alias "$A" -keypass "$P" -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US' >/dev/null
valid_key "$T" || fail 'Generated debug keystore failed validation.'
chmod 600 "$T"; mv -f -- "$T" "$K"; trap - EXIT
printf 'Verified debug keystore: %s\nAlias: %s\nCertificate: CN=Android Debug, O=Android, C=US\nBuild with: ./build.sh\n' "$K" "$A"
