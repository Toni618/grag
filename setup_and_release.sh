#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "=================================================="
echo "   AEGIS // Personal Pre-Action Shield (MVP v1.0) "
echo "   Termux -> GitHub Repo -> Auto APK Release      "
echo "=================================================="
echo ""

# Check & install required packages in Termux
for pkg in git gh jq curl; do
    if ! command -v $pkg >/dev/null 2>&1; then
        echo "[*] Installing $pkg..."
        pkg update -y && pkg install -y $pkg
    fi
done

# Authenticate GitHub CLI if not already authenticated
if ! gh auth status >/dev/null 2>&1; then
    echo "[!] You are not logged into GitHub CLI."
    echo "[*] Starting interactive GitHub login..."
    gh auth login
fi

GH_USER=$(gh api user -q ".login")
REPO_NAME="aegis-preaction-shield"

echo ""
echo "[+] Authenticated as: $GH_USER"
read -p "[?] Enter repository name (default: $REPO_NAME): " CUSTOM_REPO
REPO_NAME=${CUSTOM_REPO:-$REPO_NAME}

# Configure git identity if missing
if [ -z "$(git config --global user.name)" ]; then
    git config --global user.name "$GH_USER"
fi
if [ -z "$(git config --global user.email)" ]; then
    git config --global user.email "$GH_USER@users.noreply.github.com"
fi

# Initialize Git repository
if [ ! -d ".git" ]; then
    git init -b main
fi

git add .
git commit -m "feat: initial release of Aegis Pre-Action Shield MVP" || true

# Create GitHub repository & push
if gh repo view "$GH_USER/$REPO_NAME" >/dev/null 2>&1; then
    echo "[*] Repository already exists. Setting remote..."
    git remote remove origin 2>/dev/null || true
    git remote add origin "https://github.com/$GH_USER/$REPO_NAME.git"
else
    echo "[*] Creating public repository $GH_USER/$REPO_NAME..."
    gh repo create "$REPO_NAME" --public --source=. --remote=origin --push
fi

git push -u origin main --force

# Tag v1.0.0 to trigger GitHub Actions Release workflow
echo "[*] Tagging v1.0.0 to trigger automatic APK build & GitHub Release..."
git tag -f v1.0.0
git push -f origin v1.0.0

echo ""
echo "=================================================="
echo " SUCCESS! Your repository is live and building APK"
echo " Repo:     https://github.com/$GH_USER/$REPO_NAME"
echo " Actions:  https://github.com/$GH_USER/$REPO_NAME/actions"
echo " Releases: https://github.com/$GH_USER/$REPO_NAME/releases"
echo "=================================================="
