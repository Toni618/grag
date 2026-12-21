#!/data/data/com.termux/files/usr/bin/bash
# Usage: ./setup_myket.sh "<Base64 RSA public key>" [SKU] [owner/repo]
set -euo pipefail
if [ "$#" -lt 1 ] || [ -z "${1:-}" ]; then
  echo 'کلید عمومی Base64 مایکت را به‌عنوان آرگومان اول وارد کنید.'
  exit 2
fi
command -v gh >/dev/null 2>&1 || { echo 'برای ذخیره امن کلید، gh را نصب و وارد GitHub شوید.'; exit 2; }
gh auth status >/dev/null 2>&1 || { echo 'ابتدا gh auth login را اجرا کنید.'; exit 2; }
printf '%s' "$1" | base64 -d >/dev/null 2>&1 || { echo 'کلید عمومی، Base64 معتبر نیست.'; exit 2; }
SKU=${2:-grag_month}
REPO=${3:-Toni618/grag}
case "$SKU" in *[!A-Za-z0-9._-]*|'') echo 'شناسه محصول فقط می‌تواند شامل حروف، عدد، نقطه، خط تیره و زیرخط باشد.'; exit 2 ;; esac
printf '%s' "$1" | gh secret set MYKET_RSA_KEY --repo "$REPO"
F=app/src/main/java/com/aegis/shield/billing/LicenseConfig.kt
sed -i "s|SKU = \".*\"|SKU = \"$SKU\"|" "$F"
echo "کلید عمومی فقط در GitHub Secret با نام MYKET_RSA_KEY ذخیره شد. SKU=$SKU"
echo "در پنل مایکت، همین شناسه را به‌صورت کالای مصرفی ۳۰ روزه با قیمت ۲۵۰٬۰۰۰ تومان تعریف کن."
