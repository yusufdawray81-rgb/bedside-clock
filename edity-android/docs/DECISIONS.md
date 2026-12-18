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

## Phase 2 (2026-12-18)

- **Speech-to-text.** whisper.cpp v1.9.6, built from source in CI through CMake FetchContent, with a tiny C bridge (`app/src/main/cpp`). Native code is always compiled optimised, even in debug APKs, and only for arm64-v8a.
- **Speech model.** Multilingual whisper "base", 5-bit quantised (`ggml-base-q5_1.bin`, about 57 MB). It is downloaded once from the whisper.cpp project's free Hugging Face page on the first edit, then everything runs offline. Bundling it would make every APK update 57 MB bigger. Language is auto-detected.
- **Word timestamps.** whisper.cpp's token timestamps with one word per segment. A filler-heavy starting prompt nudges whisper to write "um" and "uh" down instead of tidying them away.
- **Fillers.** um, uh, erm, er, ah, hmm and similar are always cut. "like" is cut only when set off by a comma ("like," or after "so,"), so "I like this" stays.
- **Retakes.** A sentence ends at . ? ! or a pause over 1 s. An earlier sentence is a retake when a later one starting within 30 s shares at least 70% of the shorter one's words in order, and the shorter one has 3 or more words. The earlier take is cut. This also catches false starts and works across clips.
- **Silences.** Any pause over 0.4 s between kept words is cut, plus all silence before the first and after the last word. Each kept part keeps 0.06 s before and 0.10 s after its words for breathing room, but never reaches into a cut word. A clip with no speech at all is kept whole.
- **Projects.** Saved as `plan.json` files in app storage. The PRD's Room database comes with styles and lessons in later phases.
- **Preview.** ExoPlayer plays the kept parts as a clipped playlist. Small hiccups between parts are possible in preview; the export is seamless.
- **Export frame rate.** Transformer never invents frames: a 60 fps recording exports at 60 fps, a 30 fps recording at 30 fps. The 30 fps setting drops 60 fps recordings to 30. Size is 1080x1920 (crop to fill) for 9:16.
- **Gallery.** Exports go to Movies/Edity.
