#!/data/data/com.termux/files/usr/bin/bash
# grag: first-time setup. Creates the GitHub repo, pushes the code.
# Every push to main automatically builds the APK and publishes a new Release.
set -e
for pkg in git gh; do
  command -v $pkg >/dev/null 2>&1 || { pkg update -y && pkg install -y $pkg; }
done
gh auth status >/dev/null 2>&1 || gh auth login
GH_USER=$(gh api user -q ".login")
read -p "Repo name (default: grag): " R; REPO=${R:-grag}
[ -n "$(git config --global user.name)" ] || git config --global user.name "$GH_USER"
[ -n "$(git config --global user.email)" ] || git config --global user.email "$GH_USER@users.noreply.github.com"
[ -d .git ] || git init -b main
git add -A
git commit -m "grag v2.1: guard, mascot, nightly report, tamper lock, Myket paywall" || true
if gh repo view "$GH_USER/$REPO" >/dev/null 2>&1; then
  git remote remove origin 2>/dev/null || true
  git remote add origin "https://github.com/$GH_USER/$REPO.git"
else
  gh repo create "$REPO" --public --source=. --remote=origin
fi
git push -u origin main --force
echo "Actions:  https://github.com/$GH_USER/$REPO/actions"
echo "Releases: https://github.com/$GH_USER/$REPO/releases"
