# Edity decisions

Small design choices made while building, newest last. The PRD (docs/PRD.md) wins over anything here.

## Phase 1 (2026-12-18)

- **Repo and folder.** The Android app lives in `edity-android/` of the `bedside-clock` repo, as the owner chose. The older `edity/` web prototype and its Capacitor APK are separate and not used by this app.
- **Package name.** `com.dawray.edity.app`, so it installs next to the old Capacitor test app (`com.dawray.edity`) without clashing. The owner only sees the name "Edity".
- **Signing.** A debug-only keystore is committed at `app/debug.keystore` so each new APK installs over the last one and keeps the saved keys and settings. It protects nothing private and is never used for a store release.
- **Builds.** Every push to `main` that touches `edity-android/` runs the unit tests, builds the debug APK, uploads it as the `edity-debug-apk` artifact, and also publishes it on a GitHub Release so it can be installed with one tap.
- **Toolchain.** AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Gradle 8.11.1, minSdk 26 (Android 8), target/compile SDK 35. A known-good, stable set; upgrade only when a phase needs it.
- **Edi.** Drawn in Compose Canvas code (no image files), so it stays sharp at any size and needs no Lottie dependency. Phase 1 shows only the idle state (bob, blink, slowly turning rays); the other moods come with the screens that use them.
- **Font.** Nunito variable font bundled in the APK, so it works offline.
- **Keys.** Gemini, Unsplash and optional Groq keys are stored with EncryptedSharedPreferences. Non-secret settings (last style, music folder, export frame rate) use plain SharedPreferences behind a small `KeyValueStore` interface so they can be unit tested without a phone.
- **Music folder.** Picked with the system folder picker (`OpenDocumentTree`) and read access is kept across restarts. Nothing reads it until Phase 4.
- **Export options.** Only the frame rate is a choice (60 fps default, or 30 fps for smaller files). Resolution stays 1080p per the PRD.
- **Captions default.** Until the owner's reference videos are analysed, captions follow the Dan Martell preset. The owner wants captions to copy the look in their own reference videos.
