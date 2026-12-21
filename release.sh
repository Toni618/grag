#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

if [ ! -d .git ]; then
  echo "این پوشه مخزن Git نیست؛ ابتدا وارد پوشه مخزن GRAG شوید."
  exit 1
fi
BRANCH=$(git branch --show-current)
if [ "$BRANCH" != "main" ]; then
  echo "شاخه فعلی '$BRANCH' است؛ برای انتشار باید روی main باشید."
  exit 1
fi
if ! git remote get-url origin >/dev/null 2>&1; then
  echo "remote با نام origin تنظیم نشده است."
  exit 1
fi

# Configure Git HTTPS credentials from an existing gh login when available.
if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  gh auth setup-git >/dev/null 2>&1 || true
fi

git add -A
if ! git diff --cached --quiet; then
  git commit -m "${1:-GRAG 3.0.0: stronger local safety checks and OCR}"
else
  echo "تغییر جدیدی برای commit وجود ندارد."
fi

git push origin HEAD:main
echo "Push انجام شد؛ ساخت APK و انتشار GitHub Release از Actions اجرا می‌شود."
