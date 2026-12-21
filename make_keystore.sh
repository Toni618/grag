#!/data/data/com.termux/files/usr/bin/bash
# Re-upload the EXISTING signing key only. Do not generate a replacement for an app already released.
set -euo pipefail
command -v gh >/dev/null 2>&1 || { echo "ابتدا gh را نصب و وارد حساب GitHub شوید."; exit 1; }
REPO=${1:-Toni618/grag}
KEY="$HOME/grag.jks"
if [ ! -f "$KEY" ] && [ -f "$HOME/storage/downloads/grag-KEEP-SAFE.jks" ]; then
  KEY="$HOME/storage/downloads/grag-KEEP-SAFE.jks"
fi
if [ ! -s "$KEY" ]; then
  echo "کلید امضای قبلی پیدا نشد. کلید تازه نسازید؛ امضای نسخه‌های قبلی را از بین می‌برد."
  exit 2
fi
base64 -w0 "$KEY" | gh secret set KEYSTORE_B64 --repo "$REPO"
echo "کلید موجود در GitHub Secret ذخیره شد؛ کلید جدید ساخته نشد."
