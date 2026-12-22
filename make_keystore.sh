#!/usr/bin/env bash
# Only needed if you lose signing/. A key is already created for you in signing/.
# Creates a NEW permanent key. WARNING: apps signed with another key cannot be updated in place.
set -e
command -v keytool >/dev/null 2>&1 || { echo "Install JDK 17 first (Termux: pkg install openjdk-17)"; exit 1; }
mkdir -p signing
[ -f signing/grag-release.jks ] && { echo "signing/grag-release.jks already exists. Refusing to overwrite."; exit 1; }
PASS=$(head -c 48 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)
keytool -genkeypair -keystore signing/grag-release.jks -alias grag -keyalg RSA -keysize 4096 -validity 36500 \
  -storepass "$PASS" -keypass "$PASS" -dname "CN=Grag, OU=Mobile, O=Grag, C=IR"
printf 'storeFile=signing/grag-release.jks\nstorePassword=%s\nkeyAlias=grag\nkeyPassword=%s\n' "$PASS" "$PASS" > signing/keystore.properties
echo "Created signing/. Back it up somewhere safe (never commit it)."
