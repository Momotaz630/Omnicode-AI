# OmniCode AI — Phase 1

A native Android foundation for a standalone AI coding environment that will later integrate an embedded Ubuntu ARM64 runtime, OmniRoute and OpenCode.

## Phase 1 scope

- Jetpack Compose dark dashboard
- Navigation: Home, Agent, Files, Terminal, Settings
- Android Storage Access Framework folder picker
- Persistable folder permission request
- GitHub Actions debug APK build

**Not included yet:** Ubuntu/PRoot runtime, OmniRoute server, OpenCode server, terminal execution, project file synchronization or agent execution. These arrive in later milestones.

## Build configuration

- Android Gradle Plugin: 9.5.0
- Gradle: 9.6.0
- Kotlin: 2.4.10
- Compose BOM: 2026.11.01
- JDK: 17
- compileSdk: 37
- targetSdk: 36
- minSdk: 26

## Build on GitHub using a phone

1. Create a new GitHub repository named `OmniCodeAI`.
2. Upload the contents of this project ZIP to the repository root. Make sure `.github/workflows/android-debug.yml` is included.
3. Commit the files to the `main` branch.
4. Open the repository's **Actions** tab.
5. Select **Build OmniCode AI APK** and open the latest run.
6. Wait for the workflow to finish successfully.
7. Under **Artifacts**, download `OmniCode-AI-debug`.
8. Extract the ZIP and install `app-debug.apk` on your Android phone.

A push to `main` also starts the workflow automatically.

## Important

This repository is source code, not a prebuilt APK. The APK is produced by GitHub Actions. The first successful build must be verified in Actions before installation.

The debug APK is for testing. A release APK with a private signing key will be configured in a later release milestone. Never commit signing keys or API keys to GitHub.

## Package

`com.omnicode.ai`
