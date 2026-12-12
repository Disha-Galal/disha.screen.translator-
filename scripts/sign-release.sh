#!/usr/bin/env bash
# Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
set -euo pipefail
umask 077
: "${ANDROID_HOME:?}" "${KEYSTORE_B64:?}" "${STORE_PASSWORD:?}" "${KEY_ALIAS:?}" "${KEY_PASSWORD:?}" "${CERT_SHA256:?}"
tools="$ANDROID_HOME/build-tools/35.0.0"
input=app/build/outputs/apk/release/app-release-unsigned.apk
package=$("$tools/aapt" dump badging "$input" | sed -n '1p')
[[ "$package" == "package: name='com.disha.screentranslator' versionCode='1' versionName='1.0' "* ]]
name=Disha-Screen-Translator-1.0-arm64.apk
tmp=$(mktemp -d "${RUNNER_TEMP:-/tmp}/disha.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
printf '%s' "$KEYSTORE_B64" | base64 -d > "$tmp/store"
unset KEYSTORE_B64
"$tools/zipalign" -c 4 "$input"
"$tools/apksigner" sign --ks "$tmp/store" --ks-key-alias "$KEY_ALIAS" \
    --ks-pass env:STORE_PASSWORD --key-pass env:KEY_PASSWORD --out "$tmp/$name" "$input"
unset STORE_PASSWORD KEY_PASSWORD
"$tools/apksigner" verify --verbose --print-certs "$tmp/$name" > "$tmp/cert"
grep -qx 'Number of signers: 1' "$tmp/cert"
! grep -qi 'CN=Android Debug' "$tmp/cert" || exit 1
actual=$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$tmp/cert")
[[ "$actual" =~ ^[0-9a-f]{64}$ && "$actual" == "${CERT_SHA256,,}" ]] || { echo "Unexpected signing certificate"; exit 1; }
mkdir -p dist
mv "$tmp/$name" dist/
cd dist
sha256sum "$name" > "$name.sha256"
sha256sum -c "$name.sha256"
stat -c '%s bytes' "$name"
