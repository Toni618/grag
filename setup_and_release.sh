#!/usr/bin/env bash
# First-time setup: creates the GitHub repo, uploads the signing key as secrets, pushes the code.
# Every push to main builds the APK on GitHub Actions and publishes a Release.
# Usage: ./setup_and_release.sh [repo-name]
set -e
for c in git gh; do command -v $c >/dev/null 2>&1 || { echo "Please install $c (Termux: pkg install git gh)"; exit 1; }; done
[ -f signing/grag-release.jks ] && [ -f signing/keystore.properties ] || { echo "signing/ folder is missing. Copy it next to this script (or run ./make_keystore.sh)."; exit 1; }
gh auth status >/dev/null 2>&1 || gh auth login
GH_USER=$(gh api user -q ".login")
REPO=${1:-grag}
PASS=$(grep '^storePassword=' signing/keystore.properties | cut -d= -f2-)
ALIAS=$(grep '^keyAlias=' signing/keystore.properties | cut -d= -f2-)
[ -n "$(git config --global user.name)" ] || git config --global user.name "$GH_USER"
[ -n "$(git config --global user.email)" ] || git config --global user.email "$GH_USER@users.noreply.github.com"
[ -d .git ] || git init -b main
git add -A
git commit -m "Grag v3: Soroush, stronger detection, tamper lock, Persian SMS, Myket plans" || true
if gh repo view "$GH_USER/$REPO" >/dev/null 2>&1; then
  git remote remove origin 2>/dev/null || true
  git remote add origin "https://github.com/$GH_USER/$REPO.git"
else
  gh repo create "$REPO" --private --source=. --remote=origin
fi
base64 -w0 signing/grag-release.jks | gh secret set KEYSTORE_B64 --repo "$GH_USER/$REPO"
printf '%s' "$PASS" | gh secret set KEYSTORE_PASSWORD --repo "$GH_USER/$REPO"
printf '%s' "$ALIAS" | gh secret set KEY_ALIAS --repo "$GH_USER/$REPO"
git push -u origin main --force
echo "Actions:  https://github.com/$GH_USER/$REPO/actions"
echo "Releases: https://github.com/$GH_USER/$REPO/releases"
