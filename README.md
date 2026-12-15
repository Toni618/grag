# 🛡️ Aegis — Personal Pre-Action Shield (MVP)

**Aegis** is a real-time **Pre-Action Protection & Decision Layer** for Android that intercepts high-risk links, deceptive payment gateways, hidden subscription traps, and impulsive financial decisions *before* damage occurs.

## 🚀 One-Command Termux Setup & Auto GitHub APK Release

Run inside **Termux**:
```bash
unzip aegis-preaction-shield-mvp.zip
cd aegis_shield_mvp
chmod +x setup_and_release.sh
./setup_and_release.sh
```

### What `setup_and_release.sh` does automatically:
1. Installs `git` and `gh` (GitHub CLI) if missing in Termux.
2. Logs into your GitHub account.
3. Initializes the repository and pushes the complete Jetpack Compose Android codebase.
4. Pushes tag `v1.0.0`, triggering **GitHub Actions** to compile a signed Release APK and publish it directly under your repository's **Releases** tab.
