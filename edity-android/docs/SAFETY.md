# Is Edity safe to install? (checked 2026-12-19)

What the owner asked for: no secrets in the app, no crashes, updates install over the old version, and nothing leaves the phone without them knowing.

## Nothing leaves the phone unless you ask

Edity only goes online for these, each one started by you:

| What | When | Where it goes | What is sent |
| --- | --- | --- | --- |
| Speech model (about 550 MB on "Best words", 57 MB on "Fast") | First time you add captions or use AI editing | Hugging Face (whisper.cpp page) | Nothing about you, just the download |
| Edi's brain (1.6 GB) | Only when you tap "Download Edi's brain" and confirm | Hugging Face (Google's litert-community page) | Nothing about you, just the download |
| Stock photos | When you search in the Photos tool, or when an AI edit adds pictures | The photo sites of a list picked by hand (StockSnap, Flickr, Wikimedia Commons), and searches on Openverse and Wikimedia Commons (no account, no key) | Search words only (yours, or words from your video in AI editing). The app says it is "EdityVideoEditor", nothing about you |
| Taking noise out from behind your voice | During an AI edit | Nothing leaves the phone: the noise remover is inside the app | - |
| Your edit carrying on while you use other apps | While an edit or export runs | Nothing leaves the phone: it is a notification with a progress bar | - |

Your videos, voice, transcripts, style and projects never leave the phone. Transcription, face finding, cutouts, text reading in reference videos and Edi's brain all run on the phone.

## No secrets in the app

- Edity uses no API keys at all. Stock photos come from free libraries that need no account. An Unsplash key saved by an older version is wiped from the phone on first launch.
- The repository is checked for keys before each phase is shipped.
- The debug signing key in the repo is on purpose (agreed with the owner) so each build installs over the last. It can't be used to reach any account.

## Locked down

- `allowBackup="false"`: your projects and key aren't copied into cloud backups.
- `usesCleartextTraffic="false"`: every connection is HTTPS.
- Only the main screen is exported. Other apps can hand it videos through the normal Share menu (you pick Edity and then choose what to do); nothing else can call into Edity.
- Permissions: Internet (downloads above), network state (to warn before a big download on mobile data), videos and photos (Edity's own gallery, asked the first time you pick; read on the phone, never sent anywhere), microphone (only when you record a voice-over, asked the first time), storage on Android 9 and older (saving exports).

## Not crashing

- Edi's brain failing to load (not enough memory, damaged file) is caught: Edi falls back to the offline rules and the edit still finishes.
- Every slow job (captions, style learning, downloads, cutouts) reports errors as a message instead of closing the app.
- A cut-off brain download carries on where it stopped; a half-finished file is never used.
- Pure editing logic (cuts, timeline, style learning, Edi's commands) has unit tests that run on every build.

## Same signing, so it updates

Every APK is signed with the same committed debug key, so installing a new one updates the app and keeps your projects.
