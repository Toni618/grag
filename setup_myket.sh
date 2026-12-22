#!/usr/bin/env bash
# Usage: ./setup_myket.sh "<RSA public key from the Myket panel>" [monthly-sku] [3-month-sku]
# Defaults: grag_month (60,000 toman, 30 days) and grag_3month (150,000 toman, 90 days).
# Create both products in the Myket panel (in-app, consumable) and set their prices there.
set -e
F=app/src/main/java/com/aegis/shield/billing/LicenseConfig.kt
[ -n "$1" ] || { echo "Usage: $0 <RSA_KEY> [monthly-sku] [3month-sku]"; exit 1; }
sed -i "s|RSA_KEY = \".*\"|RSA_KEY = \"$1\"|" "$F"
[ -n "$2" ] && sed -i "s|SKU_MONTH = \".*\"|SKU_MONTH = \"$2\"|" "$F"
[ -n "$3" ] && sed -i "s|SKU_3MONTH = \".*\"|SKU_3MONTH = \"$3\"|" "$F"
grep -n "RSA_KEY\|SKU_" "$F" | cut -c1-100
