#!/data/data/com.termux/files/usr/bin/bash
# Usage: ./setup_myket.sh "<RSA public key from Myket panel>" "<SKU id of the monthly product>"
set -e
F=app/src/main/java/com/aegis/shield/billing/LicenseConfig.kt
sed -i "s|RSA_KEY = \".*\"|RSA_KEY = \"$1\"|; s|SKU = \".*\"|SKU = \"$2\"|" "$F"
grep -n "RSA_KEY\|SKU" "$F" | cut -c1-90
