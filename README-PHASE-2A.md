# OmniCode AI — Phase 2A: Ubuntu Rootfs Installer

This update adds an in-app Ubuntu 24.04.5 ARM64 root filesystem installer and Runtime dashboard. It is designed for a standalone Android app and does not require Termux.

## What this phase does

- Adds a Runtime tab and Ubuntu setup dashboard.
- Downloads the official Ubuntu Base 24.04.5 ARM64 archive from cdimage.ubuntu.com.
- Verifies the archive against the published SHA-256 digest before extraction.
- Extracts into the app-private `files/ubuntu-rootfs` directory with path traversal checks.
- Uses WorkManager foreground execution with a persistent setup notification.
- Shows install progress and allows cancellation/removal.

## Important limitation

This is Phase 2A, not the completed Linux runtime. The Android-native PRoot engine and loader are not included in this patch. The Start/Stop controls are intentionally disabled. Do not claim that Ubuntu shell, apt, Node.js, OmniRoute, or OpenCode can run yet. Those require Phase 2B: integrate and test an Android-compatible PRoot engine/loader for arm64-v8a, then connect a process/session manager.

## Apply to the existing repository

Replace these files in the repository with the matching files from this patch:

1. `app/build.gradle.kts`
2. `app/src/main/AndroidManifest.xml`
3. `app/src/main/java/com/omnicode/ai/MainActivity.kt`

Add:

4. `app/src/main/java/com/omnicode/ai/UbuntuRootfsWorker.kt`

Keep the existing root `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, Gradle wrapper settings and GitHub Actions workflow. The app module is configured for compileSdk 36 and the Compose versions used for the successful Phase 1 build.

After committing, GitHub Actions should build `app-debug.apk`. The first Ubuntu installation downloads around 29 MB and needs at least 600 MB free internal storage; allow additional space for extraction and future packages.

## Security and integrity

- The archive is fetched over HTTPS from the official Ubuntu image server.
- The exact SHA-256 is pinned in `UbuntuRootfsWorker.kt`.
- Archive paths are normalized and checked before extraction.
- The root filesystem is stored in app-private internal storage, not a shared folder.
- PRoot is not a security boundary; later shell/agent commands must still be constrained and confirmed.

## Source reference

Ubuntu Base 24.04.5 ARM64 archive and SHA256SUMS:
https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/
