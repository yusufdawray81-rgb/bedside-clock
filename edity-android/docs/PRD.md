# Edity PRD for Claude Code

> Copy of the PRD Claude Doc (https://claude.ai/artifact/AzPBpub5qTTQNWqNTzJrgc), taken 2026-12-18. The doc is the source of truth.

Dec 18, 2026 · @Yusuf Dawray

Build Edity, a personal Android app that turns raw talking-to-camera clips into a finished, post-ready video in the owner’s own style, with a cheeky sun mascot called Edi as the AI co-editor.

## Goal and definition of done

Edity is done when the owner can add raw clips on their Android phone and get back a video, edited in their style, that they would post without changes. The target is under 5 minutes from import to export for a 60-second short.

The owner, and only user, is a creator with no computer and no budget. They film talking-to-camera shorts for TikTok and Instagram, plus a \~15-minute YouTube video each week that gets clipped into shorts.

Hard constraints for every decision:

- Android only, installed as an APK (no Play Store needed).
- Free services only. Any paid API is off the table.
- Works on a mid-range phone: preview at low resolution, render full quality only at export.
- The owner’s API keys are typed into Settings and stored on the device, never in the code.

## Core flow

The whole app serves one loop: clips in, finished video out, fixes teach the style. Edity asks no questions before an edit.

1. Owner taps the big “+” and picks one or more raw clips from the gallery, in order.
2. Owner picks a style (the last-used style is preselected) and taps **Edit it, Edi**.
3. Edi shows a fun progress screen with jokes while the pipeline runs (see Auto-edit pipeline).
4. The finished video plays full screen. Edi hypes it in one line.
5. Owner either exports, or tells Edi what to change (voice or text), or opens the timeline.
6. Every change is saved as a lesson in the style profile.
7. Export renders 1080p 60fps MP4 to the gallery and shows the written post text and hashtags, with Share to TikTok, Share to Instagram, and Schedule buttons.

Long video flow: for a clip over 3 minutes, Edity edits the full video for YouTube (16:9) and also offers **Find shorts**, which returns the 3 to 8 best moments, ranked, each auto-edited as a 9:16 short.

## Features

Each feature lists what it must do; the checkbox is its test.

### Auto-edit pipeline

Runs in this order and writes one edit plan (see Architecture). The renderer only ever reads the plan.

1. **Merge**: join clips in the chosen order.
2. **Transcribe**: word-level timestamps.
3. **Clean cut**: cut silences over 0.4 s (configurable per style), filler words (um, uh, like as filler) and retakes. A retake is a sentence that repeats an earlier one within 30 s; keep the later take.
4. **Hook title**: a 3 to 8 word title at the top for the first 3 s, written by the AI from the transcript.
5. **Captions**: word-by-word animated captions in the style’s caption preset.
6. **Zooms**: punch-ins of 110 to 130% on emphasis words, eased, centred on the face from on-device face detection, eyeline kept at the same height.
7. **Stock photos**: 2 to 4 photo clusters per minute, from Unsplash, matched to nouns in the transcript, popping in on the word.
8. **Music**: one royalty-free track from the local library, chosen by mood tag, ducked under speech, cuts and photo pops snapped to its beats.
9. **Sound effects**: whoosh on zooms, pop on photos and captions keywords, from a bundled free pack.
10. **Audio**: noise reduction, then loudness to -14 LUFS.

- [ ] A 60 s raw clip with 3 pauses, 2 “um”s and 1 retake comes back with all of them removed.
- [ ] No caption, title or photo leaves the safe zone (13-87% width, 15-85% height); nothing sits on the face.
- [ ] A 60 s short finishes the pipeline in under 3 minutes on a mid-range phone with internet.

### Style profile

A style is a saved set of numbers and choices: caption font, size, colours, stroke, animation, position; cut pace; zoom frequency and strength; photo density; music mood and volume; sound-effect level; hook style. Four ways to set it:

- **Reference videos**: owner adds 1 to 5 videos they like. Edity samples frames and audio and asks Gemini to fill in the style fields. Owner sees the result as plain sliders and can adjust.
- **Presets**: ships with 4 (Dan Martell talking head, Clean minimal, Hype fast-cut, YouTube long-form). Owner can save their own.
- **Describe it**: “fast cuts, bold yellow captions” in chat updates the fields.
- **Learns from fixes**: every chat or timeline change after an auto-edit is stored as a lesson (“owner removed zoom on a question”). Lessons are sent with future edit requests; after 3 matching lessons the style field itself changes and Edi says so.

* [ ] After the owner removes the same kind of effect in 3 edits, the 4th auto-edit leaves it out.

### Edi, the chat co-editor

A chat panel on the preview screen. Hold the mic to speak (on-device speech-to-text) or type. Edi turns a request into changes to the edit plan, shows what changed, and allows undo.

Must handle at least: remove or move a cut, change a caption word, remove or add a zoom, swap a stock photo (“show a laptop here”), change the music, make it shorter (“get it under 45 seconds”), change the hook, restyle captions.

- [ ] “Remove the zoom at 12 seconds” removes exactly that zoom, and Undo brings it back.

### Timeline

A CapCut-style multi-track timeline: video, captions, photos, music, sound effects. Pinch to zoom, drag to trim, tap to edit, split, delete, reorder. Beat markers shown on the music track. Changes write to the same edit plan.

### Export, post text and sharing

- 1080p, 60fps, H.264 MP4 to the gallery. 9:16 for shorts, 16:9 for YouTube.
- Post text: a caption and 5 to 10 hashtags for TikTok and Instagram, in the owner’s voice, editable, one-tap copy.
- Share buttons open the Android share sheet aimed at TikTok or Instagram with the file attached.
- Schedule: pick a date and time; Edity sends a notification then, which opens the share step with the caption copied. (Direct auto-posting is out of scope; see Out of scope.)

### Find shorts (long videos)

For the weekly YouTube video: the AI reads the transcript and returns 3 to 8 self-contained moments of 20 to 60 s, each with a score out of 100 and a one-line reason. Each is reframed to 9:16 on the face and auto-edited in the chosen style.

## Screens and design

The look is warm and playful: a golden accent on a deep navy base, so videos pop against the background. Edi is the main character on every screen.

### Design tokens

| Token | Value |
| --- | --- |
| Background | Deep navy #0E1A33 |
| Surface (cards, panels) | #17264A |
| Accent (buttons, highlights) | Golden #F5B82E |
| Accent warm (Edi’s glow, gradients) | #FF8A3D |
| Text | Cream #FFF6E5; muted #A9B4CC |
| Corner radius | 20 dp cards, full pill buttons |
| Type | A rounded sans (e.g. Nunito) for UI; captions use the style’s own font |

### Edi

A round, cheeky sun with expressive eyes and a grin. States: idle (gently bobbing), thinking (spinning rays), hyped (bouncing, sparkles), roasting (eyebrow raised), sleepy (offline or rate-limited). Built as a vector or Lottie animation so it scales. Voice: a cheeky hype-man who jokes, roasts bad takes kindly and hypes good ones; short lines, never mean, never in the way of the task.

### Screens

1. **Home**: Edi greets the owner, a big golden “+” to start, recent projects as video thumbnails, a weekly “videos made” streak.
2. **Pick clips**: gallery picker with order numbers on selected clips; style chips along the bottom; **Edit it, Edi** button.
3. **Editing (progress)**: Edi animated, each pipeline step ticks off with a joke line, a progress bar.
4. **Preview**: full-screen 9:16 player; Edi chat drawer slides up; buttons for Timeline and Export.
5. **Timeline**: tracks for video, captions, photos, music, sound effects; beat markers; undo and redo.
6. **Export**: render progress, then post text, hashtags, Share and Schedule buttons.
7. **Styles**: list of styles; each opens sliders and a live caption preview; add reference videos here.
8. **Find shorts**: ranked list of moments with score, reason, and a play button; “Edit all” button.
9. **Settings**: API keys (Gemini, Unsplash, optional Groq), music library folder, default style, export options.

## Architecture

The AI never touches pixels. It writes a JSON **edit plan**; a deterministic on-device renderer draws the preview and the export from it. Chat edits, timeline edits and style lessons all change the same plan, which makes undo, preview and “learn from fixes” simple.

### Edit plan (shape)

```json
{
  "version": 1,
  "aspect": "9:16",
  "styleId": "dan-martell",
  "sources": [{"id": "c1", "uri": "content://..."}],
  "segments": [{"src": "c1", "in": 0.80, "out": 6.42}],
  "words": [{"t": 0.80, "d": 0.31, "text": "Most", "emphasis": false}],
  "hook": {"text": "I quit my phone for 7 days", "start": 0, "end": 3},
  "captions": {"preset": "bold-yellow-pop", "y": 0.62},
  "zooms": [{"t": 4.1, "d": 1.2, "scale": 1.2, "ease": "easeOutCubic"}],
  "overlays": [{"type": "photo", "url": "https://images.unsplash.com/...", "t": 7.3, "d": 1.5, "box": [0.2, 0.18, 0.6, 0.3]}],
  "music": {"file": "lofi-03.mp3", "gainDb": -18, "duckDb": -8, "beats": [0.5, 1.0]},
  "sfx": [{"file": "whoosh.wav", "t": 4.1}],
  "audio": {"denoise": true, "targetLufs": -14}
}
```

### Tech stack

| Part | Choice |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 with custom theme |
| Preview | Media3 ExoPlayer plus a Compose overlay layer that draws captions, hook, photos and zooms from the plan |
| Export | Media3 Transformer with custom effects for zooms and overlays; 1080p 60fps H.264 + AAC |
| Transcription | whisper.cpp on device (base model, word timestamps) as default; optional Groq free-tier Whisper API for speed |
| Brain (style analysis, edit plan, hook, chat, post text, Find shorts) | Gemini API free tier, current Flash model, JSON output mode |
| Face tracking | ML Kit Face Detection (on device) |
| Voice input | Android SpeechRecognizer |
| Stock photos | Unsplash API (free key), attribution saved with each photo |
| Music | Local library folder the owner fills with royalty-free tracks (e.g. YouTube Audio Library); Edity tags mood and detects beats on device |
| Sound effects | Small free pack bundled in the APK |
| Storage | Room database for projects, styles and lessons; files in app storage |
| Keys | EncryptedSharedPreferences, entered in Settings |

### Free-tier rules

- Send Gemini the transcript, a few still frames and the style profile, never whole video files.
- Cache every AI answer per project; retry with backoff on rate limits and show Edi “sleepy” with a clear message.
- Every step that can run offline (cutting, captions from on-device transcript, zooms, music, export) must still work without internet, using the last style profile.

## Build phases

Build in this order; each phase ends with an APK the owner installs and tests on their phone before the next starts.

| Phase | Delivers | Done when |
| --- | --- | --- |
| 1. Skeleton | Theme, Edi idle animation, Home, Pick clips, Settings with keys, GitHub Actions APK build | APK installs and opens on the owner’s phone |
| 2. Clean cut | Merge, on-device transcription, silence, filler and retake cuts, preview player, export 1080p60 | A raw clip exports with the dead space gone |
| 3. Look | Captions, hook title, zooms with face tracking, safe-zone layout, audio cleanup to -14 LUFS | Export matches the layout rules |
| 4. Extras | Unsplash photos, music library with beat sync and ducking, sound effects | A full auto-edit from one tap |
| 5. Style | Presets, reference-video analysis, style sliders | Two different styles give clearly different edits |
| 6. Edi chat and timeline | Voice and text chat edits, undo, multi-track timeline, lessons from fixes | The test commands in Features all work |
| 7. Ship | Post text and hashtags, Share, Schedule notifications, Find shorts | Weekly YouTube video gives ranked, edited shorts |

### Getting the APK with no computer

1. Create a free GitHub account and an empty repo called `edity` on the phone.
2. Open Claude Code on the web (claude.ai/code) from the phone, connect the repo, and paste this PRD.
3. Claude Code adds a GitHub Actions workflow that builds a debug APK on every push and uploads it as a build artifact.
4. On the phone, open the repo’s Actions tab, download the APK, and install it (allow installs from the browser once).

Claude Code must not commit API keys; the owner types them into Edity’s Settings.

## Out of scope for v1

- **Direct auto-posting to TikTok**: unaudited apps can only post privately to private accounts ([TikTok docs](https://developers.tiktok.com/doc/content-sharing-guidelines)). v1 uses the share sheet and scheduled reminders.
- AI-generated video or images (Higgsfield-style generation): costs credits; stock photos are real only.
- iPhone, web or desktop versions; accounts, sync or other users.
- 4K export.

## Open questions

- [ ] Which phone model will Edity run on? This sets the whisper model size and preview resolution.
- [ ] Which 1 to 5 reference videos should seed the first style?
- [ ] Which font and colours should the default caption preset use until the references are analysed?
- [ ] Is Edi’s art drawn by the owner, generated, or made by Claude Code as a simple vector?

## Sources

Research behind these choices: [Edity research doc](https://claude.ai/artifact/4snWLku62Vki2zfKyjx3U7).
