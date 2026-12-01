# FolderSeal for Android

Encrypt a folder on internal storage or an SD card, including nested folders. Each run creates a fresh output directory. Source files are opened for reading only. Each encrypted file has its own random name ending in .fseal. Directory names, file counts and approximate sizes are visible.

## Use on your phone

1. Install FolderSeal.apk on Android 9 or later.
2. Tap **Create and save a new key**. Store the 32-byte key separately from the encrypted folder and keep a backup. Anyone with the key and an encrypted copy can restore it. If the app restarts, tap **Open existing key**.
3. Choose a source folder and a separate output folder. To use your SD card, open the system picker's side menu and select the card.
4. Tap **Encrypt folder and subfolders**. Keep the app open until the count appears.
5. To restore, load the same key, choose an output folder, tap **Restore one encrypted file**, and select a .fseal file. The app authenticates the contents before publishing a copy under the original filename. Leave enough internal space to stage one restored file.

This build runs one user-initiated job at a time. If Android kills a job, a partial output can remain. Completed copies are independently recoverable. Start a new run to retry. A fresh session folder avoids overwriting earlier backups.

## Encryption

Google Tink 1.16.0 AES-GCM-HKDF Streaming AEAD. The master key uses SecureRandom, file keys use HKDF-SHA256, and segments use AES-256-GCM. The encrypted payload includes the original filename. There is no internet permission or account. A forgotten key cannot be recovered from the app.

## GitHub Actions

Push this project to a repository with Actions enabled. The Android APK workflow runs the round-trip, wrong-key, corruption, truncation and appended-data tests, builds the APK and verifies the APK signature. Open a completed run and download the FolderSeal-APK artifact.

Run locally on Linux with JDK 17, zip, curl, Android SDK platform 34 and build-tools 34.0.0. Set ANDROID_HOME and run bash build.sh. Builds reuse the signing key inside the local build directory. Fresh Actions runners use new APK signing keys, so installing a later artifact can require uninstalling the earlier build first. User-chosen files and the separately saved recovery key live outside the app. Never commit the build directory or private keys.
