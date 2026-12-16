#!/data/data/com.termux/files/usr/bin/bash
# One-time: create a permanent signing key and store it as a GitHub secret.
# A permanent key is REQUIRED for updates and for Myket billing to work.
set -e
command -v keytool >/dev/null 2>&1 || pkg install -y openjdk-17
REPO=${1:-Toni618/grag}
rm -f $HOME/grag.jks
keytool -genkeypair -keystore $HOME/grag.jks -alias aegis_key -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass aegis2026shield -keypass aegis2026shield -dname "CN=grag, OU=Mobile, O=grag, C=IR"
base64 -w0 $HOME/grag.jks | gh secret set KEYSTORE_B64 --repo "$REPO"
mkdir -p ~/storage/downloads 2>/dev/null && cp $HOME/grag.jks ~/storage/downloads/grag-KEEP-SAFE.jks || true
echo "Done. Back up grag-KEEP-SAFE.jks (Downloads). If you lose it you cannot update the app."
