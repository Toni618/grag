#!/data/data/com.termux/files/usr/bin/bash
# First-time repository setup. Existing remote history is never overwritten.
set -euo pipefail
for package in git gh; do
  command -v "$package" >/dev/null 2>&1 || { pkg update -y && pkg install -y "$package"; }
done
gh auth status >/dev/null 2>&1 || gh auth login
GH_USER=$(gh api user -q ".login")
read -r -p "Repo name (default: grag): " R
REPO=${R:-grag}
[ -n "$(git config --global user.name || true)" ] || git config --global user.name "$GH_USER"
[ -n "$(git config --global user.email || true)" ] || git config --global user.email "$GH_USER@users.noreply.github.com"
[ -d .git ] || git init -b main
git branch -M main
git add -A
if ! git diff --cached --quiet; then
  git commit -m "GRAG 3.0: safer local content checks and OCR"
fi
if gh repo view "$GH_USER/$REPO" >/dev/null 2>&1; then
  if git remote get-url origin >/dev/null 2>&1; then
    git remote set-url origin "https://github.com/$GH_USER/$REPO.git"
  else
    git remote add origin "https://github.com/$GH_USER/$REPO.git"
  fi
else
  gh repo create "$REPO" --public --source=. --remote=origin
fi
# Deliberately no --force: divergent remote history must be reconciled, not erased.
git push -u origin main
echo "Actions:  https://github.com/$GH_USER/$REPO/actions"
echo "Releases: https://github.com/$GH_USER/$REPO/releases"
