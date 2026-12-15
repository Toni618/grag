#!/data/data/com.termux/files/usr/bin/bash
# Later updates: ./release.sh "what changed"
set -e
git add -A
git commit -m "${1:-update}" || true
git push origin main
echo "Building a new release on GitHub Actions..."
