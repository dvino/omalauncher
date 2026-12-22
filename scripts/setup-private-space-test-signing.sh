#!/usr/bin/env bash
set -euo pipefail
umask 077
repo=dvino/omalauncher
dir="${XDG_DATA_HOME:-$HOME/.local/share}/omalauncher-test-signing"
key="$dir/keystore.p12"
pass="$dir/password"
for bin in gh keytool openssl base64 sha256sum; do
  command -v "$bin" >/dev/null || { echo "Missing command: $bin" >&2; exit 1; }
done
actor=$(gh api user --jq .login)
test "$actor" = dvino || { echo "Sign in to GitHub CLI as dvino first." >&2; exit 1; }
existing=$(gh secret list -R "$repo" --json name --jq '.[] | .name' )
if [ ! -f "$key" ] && { printf '%s\n' "$existing" | grep -q '^OMALAUNCHER_TEST_' || [ -e "$pass" ]; }; then
  echo 'Signing data already exists. Restore the original key and password, do not create a replacement.' >&2
  exit 1
fi
mkdir -p "$dir"
chmod 700 "$dir"
if [ ! -f "$key" ]; then
  openssl rand -hex 32 > "$pass"
  export KS_PASS="$(cat "$pass")"
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias omalauncher-test \
    -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Omalauncher PS Test' -storepass:env KS_PASS
fi
test -s "$pass"
export KS_PASS="$(cat "$pass")"
cert=$(keytool -exportcert -keystore "$key" -alias omalauncher-test -storepass:env KS_PASS | sha256sum | cut -d' ' -f1)
base64 < "$key" | tr -d '\n' | gh secret set -R "$repo" OMALAUNCHER_TEST_KEYSTORE
gh secret set -R "$repo" OMALAUNCHER_TEST_KEYSTORE_PASSWORD < "$pass"
printf '%s' "$cert" | gh secret set -R "$repo" OMALAUNCHER_TEST_CERT_SHA256
unset KS_PASS
printf 'Signing configured. Keep a private backup of %s.\n' "$dir"
