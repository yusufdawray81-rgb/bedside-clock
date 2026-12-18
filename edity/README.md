# Edity

Phone-first AI video editor, packaged as an Android app (APK) with Capacitor. Mascot: **Edi** the sun. Full spec: `../EDITY_BUILD_SPEC.md`.

## How the APK is built
The Next.js app is exported as static files (`out/`) and wrapped by Capacitor (`android/`).
GitHub Actions builds it on every push to `claude/edity-apk` (`.github/workflows/edity-apk.yml`)
and uploads `edity-debug.apk` as the `edity-apk` artifact.

Locally (needs Node 24, JDK 21 and the Android SDK):
```bash
npm install
npm run android:sync
cd android && ./gradlew assembleDebug
```

Everything (projects, settings, video files) stays on the phone. There is no server and no passcode in the app version.
