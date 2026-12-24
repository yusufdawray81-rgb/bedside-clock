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

## Phase 3 (2026-12-18)

- **One painter for preview and export.** `render/OverlayPainter` draws captions and the hook with Android's Canvas. The preview draws it over the player; the export draws it into a full-frame bitmap overlay that is only redrawn when the caption, the spoken word or a pop-in step changes.
- **Output timeline.** Media3 gives effects each frame's time on the finished video (first kept part starts at 0, each next part follows), so zooms and overlays read the plan's output times directly. One shared set of effect instances is used for every kept part.
- **Captions (default preset "bold-white-gold").** Up to 3 words or 18 characters per group, breaking at sentence ends and pauses. Bold white Nunito with a thick black outline; the word being spoken turns golden (#F5B82E); each group pops in over 120 ms. These follow the Dan Martell preset until the owner's reference videos set the real look (Phase 5).
- **Hook title.** Gemini (`gemini-flash-latest`, Google's alias for the current Flash model, JSON mode) writes it from the kept transcript when a key is set. Without a key, offline or when rate-limited (3 retries with backoff), the opening sentence is used, trimmed to 3 to 8 words. Shown for the first 3 s as navy text on a golden rounded box.
- **Safe zone and faces.** ML Kit face detection (bundled model, offline) looks at 5 frames per clip. Captions and hook pick the first spot that sits inside 13-87% width and 15-85% height and stays clear of every face (with a margin). Default caption line is 66% down; the hook goes above the head, or under the captions if the face fills the top.
- **Emphasis and zooms.** Offline: a word is emphasised if it's at least 3 dB louder than the median of its neighbours, or is a number or ends in "!". Zooms land on emphasis words after the hook, at most one per style interval (Dan Martell every 4 s at 120%; Clean minimal 7 s at 112%; Hype 2.5 s at 130%; YouTube 8 s at 110%), always clamped to 110-130%. Each zoom eases in over 0.25 s (easeOutCubic), holds, eases out over 0.3 s, and scales about the point between the eyes so the eyeline stays put.
- **Audio.** Loudness is measured (ITU-R BS.1770 with gating) on the kept speech. Export applies: 80 Hz high-pass, a gentle noise gate (at most -12 dB, threshold just above the measured room noise), gain to -14 LUFS, and a soft limiter so nothing clips. Full spectral noise reduction is heavier and not needed yet.
- **YouTube long-form preset** now exports 16:9 (1920x1080).

## Phase 4 (2026-12-18)

- **The bed.** Music (ducked under speech) and all sound effects are pre-mixed on the phone into one mono 44.1 kHz `bed.wav` per project, the length of the video. Preview plays it next to the video (re-synced if it drifts over 150 ms); export mixes it in as a second audio sequence. Same file both ways, so they match.
- **Music choice.** Tracks in the Settings folder are analysed once (first 60 s: tempo, beat phase, loudness) and remembered in `music_index.json`; up to 3 new tracks are analysed per edit so a big library gets tagged over time. Mood comes from the file name if it says so ("lofi", "chill", "hype", "upbeat"...), otherwise tempo: 125+ BPM energetic, under 95 calm, else upbeat. Each style wants a mood (Dan Martell upbeat, Clean minimal calm, Hype energetic, YouTube calm); the same project always picks the same track.
- **Beat sync.** Beats come from an onset-strength curve with autocorrelation tempo (70-180 BPM) and best-fit phase. The music start point is chosen (within one beat) so the most cuts land on beats; photo pop-ins and zooms snap to a beat when one is within 0.12 s. Speech timing is never moved.
- **Levels.** Music sits 12 dB under the -14 LUFS speech for Dan Martell (style setting), ducks a further 8 dB while anyone speaks with 150 ms ramps, fades in over 0.3 s and out over 1.5 s.
- **Photos.** Need an Unsplash key and internet. Gemini picks concrete words and search terms when a key is set; otherwise longer non-filler words are used. 2 to 4 photo moments per minute (style setting), never during the hook, at least 4 s apart, each shown 1.6 s. The photo box is the biggest spot in the safe zone clear of the face and hook that still leaves room for a caption line; captions move to that line while the photo shows. Photos are fetched already cropped to the box by Unsplash's image service, the download is reported to Unsplash as its rules ask, and the photographer is credited in the plan and on the preview screen.
- **Sound effects.** Synthesised on the phone (no files or licences): a whoosh just before each zoom and a pop on each photo and on emphasis words that aren't already near an effect.

## Redesign, phase 1 (2026-12-19)

- **Whole app redesigned** after an interview with the owner: three tabs (Projects, AI editing, Normal editing), a Projects grid, and a timeline editor laid out like the owner's reference screenshots, in Edity's own look. Design rules live in `docs/DESIGN.md` (Quiet genre with Edi as the one character; near-black background, gold as the only accent).
- **Style chips and "Edit it, Edi" are gone.** The AI tab runs the existing on-device pipeline with the default preset until phase 3 learns the owner's style from their reference videos.
- **Reference videos are copied into app storage** (not linked), so they survive the original being deleted. Links from TikTok/Instagram/YouTube were ruled out with the owner: downloading from them breaks easily and goes against those apps' terms.
- **Gemini removed.** No API keys except the optional Unsplash key. Phase 3 brings an on-device open model.
- **The plan stays the single source of truth.** Timeline edits are pure functions in `edit/TimelineOps.kt` (unit-tested) and every committed plan goes into an undo history.
- **Added sound is pre-mixed into one WAV** (`mix-*.wav`, AI music and effects plus the audio track), which preview and export both play next to the clips. Re-mixed after each change that affects sound; decoded audio is cached in memory so this is quick.
- **Export is 1080p at up to 60 fps.** Frames are never invented: a 60 fps clip exports at 60, a 30 fps clip stays 30 (doubling frames adds file size, not smoothness).
- **Known limit:** AI-placed zooms, title and photos sit at fixed times, so cutting before them shifts what they line up with. Phase 2 moves them with the cut.
- **Portrait only**, so the editor never restarts mid-edit on rotation.

## Redesign, phase 2 (2026-12-19)

- **Layers.** Text, stickers, photos, cutouts and doodles are all one `Layer` type in the plan (position, scale, rotation, time range). One painter (`render/LayerPainter`) draws them in the preview and in the export, so they match.
- **Cuts ripple.** Deleting, trimming or duplicating a clip now shifts layers, AI zooms, the title and photos with it. Audio track clips stay where they are (they're timed to the music, not the picture).
- **Colour.** Adjust (brightness, contrast, saturation, warmth) and 8 filters are one 4x4 colour matrix, applied live to the preview and in the export. No LUT files.
- **Captions** use the on-device whisper model (downloaded once). Five looks; tap any word to fix it.
- **Remove pauses** finds quiet gaps over 0.6 s from the sound level (threshold from the clip's own loudness) and cuts them, leaving 0.12 s either side.
- **Cutout** uses ML Kit selfie segmentation on the phone. Works for people only; Edi says so if no person is found.
- **Voiceover** records AAC on the phone and lands on the audio track. Sound effects stay synthesised (no files, no licences).
- **Edi the buddy** gives rule-based tips from the plan (no model yet) and runs small jobs: remove pauses, clean sound, captions, add a title. Phase 3 swaps the tips for the on-device model.

## Redesign, phase 3 (2026-12-19)

- **Edi's brain is Qwen 2.5 1.5B Instruct** (Apache 2.0), run by Google's MediaPipe LLM runtime from the `litert-community` Hugging Face page (8-bit, 1.6 GB, 1280-token window). Gemma 3 1B was the first choice but its download needs a Hugging Face account and licence click; Qwen is the same kind of open on-device model with no login. Downloaded only when the owner taps Download (resumes if cut off, checks free space, warns on mobile data). MediaPipe's newer LiteRT-LM needs Kotlin 2.3, so the older stable `tasks-genai` is used for now.
- **Not retrained.** As agreed with the owner, Edi adapts instead: the learned style and the owner's latest fixes go into every request. Every answer is checked strictly (titles 3 to 8 words, known commands only, photo words that exist in the transcript); anything else falls back to the offline rules, so the model can never break an edit.
- **Learning from reference videos** happens on the phone: frames every 1/3 s for cuts and punch-ins (frame differences and a best-fit zoom), ML Kit text recognition once a second for captions (the text that keeps coming back at the same height; colours read from the pixels, highlighted word, outline, box, size, words per line), the sound for a music bed (are the gaps between words filled?) and its tempo, and the average colour. Each video is measured once and cached; the style is the median across videos.
- **Fonts can't be identified from a video**, so the learned look picks the closest of Edity's fonts by stroke weight.
- **Learning from fixes** happens after each export of an AI edit: whatever changed since the AI's version (caption look or position, zooms, photos, cutting, colour, music, title) moves the style 35% of the way towards it and is noted. The baseline then moves to the export, so nothing is counted twice.
- **Ask Edi** understands common requests with word rules first (instant, offline) and asks the brain only when the rules don't match.
- **Stock photos in the editor** come from Unsplash with the owner's key; the photographer is credited on the layer.
- Safety pass: see `docs/SAFETY.md`.

## Exact-style learning (2026-12-19)

The owner asked Edity to learn exactly how their reference videos are edited, minus the music, and to drop the yellow caption default.

- **Structure: opening, middle and ending.** Cuts are timed per video; the first 5 s (or first fifth) and the last 5 s are measured separately from the middle, so an edit can cut faster at the start like the references. Where a clip has no real cut for longer than the learned pace, Edity adds jump-zoom "cuts" (instant punch-in, then back out on the next one), snapped to the start of a word.
- **Title and closing line** are found with text recognition: text near the top in the opening seconds that isn't the captions and isn't on screen all video (that's a username). The ending keeps its words ("Follow for more"). Each is used only if at least half the references have one; otherwise AI edits get no title.
- **Pictures:** cut-aways (frames with no face in a talking video) and cards (a still box that pops up beside the face). Edity learns how often, how long, where cards sit, whether they show in the opening, and what they show (ML Kit image labelling, bundled model). AI edits then place Unsplash photos the same way and ask for the same kinds of picture.
- **Fonts are matched by shape.** The words read in a video are drawn in each of Edity's fonts and compared (width for height, how heavy). Bundled OFL fonts added for this: Montserrat ExtraBold, Poppins ExtraBold, Bebas Neue, Anton, Archivo Black.
- **Mood** is one or two words from pace, zooms and colour; the colour grade still leans the way the references do.
- **Music is not learned** (owner's choice). Music still comes from the owner's music folder.
- **No yellow.** The default caption highlight is white; a highlight colour is used only when it clearly shows in the owner's videos (40% of caption lines). The default title is white on a dark box.
- **Speech-to-text:** captions now use whisper large-v3-turbo (q5_0, about 550 MB, beam search 5) by default, downloaded once. If it can't be downloaded or doesn't fit, Edity falls back to the small model. Settings has "Best words" / "Fast".
- Reference stats are cached per video as `<name>.v2.json`, so old caches are re-measured once.

## AI research update (2026-12-19, overnight)

Research notes: `docs/AI-RESEARCH.md`.

- **Script tool (edit by transcript).** Every word you said, in play order, as paragraphs. Tap words (or "Pick a range", or "Pick ums") and Cut. Each cut takes half the pause on either side so the rhythm stays natural; text, photos and zooms after it move with the footage (`edit/ScriptOps.kt`, unit-tested). Words aren't marked as cut in the plan: anything outside the kept clips simply doesn't play, so undo brings it straight back. If a clip hasn't been heard yet, Script listens first without turning captions on.
- **Find the best clips.** One long video in, the 3 best 20-60 s moments out, each fully AI-edited in your style as its own project named "Clip 1: <opening words>". Scoring is offline rules (`ai/ClipFinder.kt`, unit-tested); see the research note. The face is found once and shared by all clips.
- **Share to Edity.** Gallery/Camera "Share" opens Edity with three choices: edit in my style, find the best clips, edit it myself. Shared videos keep a lasting permission when the sharing app allows; otherwise they're copied into Edity's storage (only if 500 MB stays free) so the project opens tomorrow. Copies no project uses are deleted after a day. Edity is `singleTask` so a share lands in the open app.
- **Not added (on purpose):** voice cloning, avatars and eye-contact fixes need cloud models or would send your face and voice off the phone.
- **Auto-reframe (wide footage, vertical video).** When an AI edit or a found clip comes from one landscape video, the 9:16 crop is centred on the speaker's face instead of the middle (kept inside the picture). Faces, captions, title and zooms are all placed in the reframed frame. Export slides the frame before cropping (`render/ReframeEffect`, which leaves non-wide clips alone); the preview shows the full-width picture slid the same way. Adding more clips to such a project turns reframe off, since new clips may be shaped differently.
- **Ask Edi** now understands "script" / "cut words" (opens Script) and "remove the ums" (listens if needed, then cuts every um).

## Stock photos without a key (2026-12-20)

The owner asked for stock pictures with no key in the app at all.

- **Unsplash is gone.** Pictures come from **Openverse** (WordPress's open library of Creative Commons pictures, keyless) and, when Openverse finds too few or its free daily limit is used up (about 10 searches a day without an account), from **Wikimedia Commons** (keyless). Both get a plain `User-Agent` naming the app; nothing about the owner is sent, only the search words.
- **Only pictures free to use in a posted video:** public domain, CC0 and CC BY. Share-alike (BY-SA), non-commercial and unclear licences are skipped.
- **Credit.** CC BY needs the author credited. The credit ("Photo by X, CC BY 2.0, via Openverse") is on the photo's layer and in the plan; Settings tells the owner to paste it into the post caption.
- Photos are downloaded at full size (capped at 40 MB) and centre-cropped on the phone to the box size, since neither library crops for us.
- The Unsplash key field is removed from Settings, and any saved key is wiped on first launch.

## Ideas from Cobble (2026-12-20)

The owner asked to study Cobble (cobble.video, an iPhone AI editor) and bring over what makes it good. From its site and App Store page: it keeps the best take of each line, asks instead of guessing, has a "Why?" on every AI edit with an undo for just that one, a style card, and a full timeline underneath. Edity already had the style card, the timeline, plain-words requests and one-step undo; it keeps everything on the phone (Cobble sends words and frames to a cloud model).

- **Best take of each line.** Retakes are grouped (every take of the same line, not just pairs) and the best one is kept: most complete, ends on a finished sentence, fewest ums, fewest stumbling pauses. Near-ties still go to the last take. (`CleanCut.markRetakes`, `takeScore`.)
- **Why?** A tool in the editor lists every choice the AI made (title, each cut um, each dropped take, each zoom, each photo) with the reason, and undoes just that one. Putting cut words back re-inserts that bit of the source right where it was said and moves later text, photos and zooms along (`edit/Decisions.kt`).
- **Asks instead of guessing.** When Ask Edi doesn't understand a request, it shows "Did you mean…" with the 3 closest jobs instead of an error.
- **Not copied:** cloud AI, accounts, watermarks, monthly limits.

## Three kinds of video (2026-12-20)
- Owner asked for Cobble's last missing idea: tell talking-to-camera, voiceover and montage apart and edit each its own way.
- Detection (plan/VideoKind.kt, pure + tested): under 15% of the footage with speech, or fewer than 6 words, is a montage (whisper often "hears" a few words in music). Otherwise, if at least half the talking happens in clips with a face at least 12% of the frame tall, it's talking to camera; if not, a voiceover.
- Talking: unchanged edit. Silent clips inside it are b-roll and keep only their middle 3 s.
- Voiceover: same speech cut, but no face zooms or face reframe, captions placed as if no face, and full-screen photo cut-aways (1.5x as many).
- Montage (plan/MontageCut.kt): the song is picked first, pieces are a whole number of its beats (1.2-3.2 s, near the learned shot length or 2 s), spread across every clip, at most 60 s. No title, zooms or captions; clips' own sound at 35% under the song.
- The AI tab has Auto / Talking / Voiceover / Montage pills so the owner can override. "Why?" shows which kind was picked and why, and Edi says so when the editor opens on a voiceover or montage.

## Free presets library (2026-12-20)

- **One library, used by the pickers and the AI.** `presets/PresetLibrary.kt` lists every sound, caption style, transition, film look, filter and font with an id. Details, sources and licences: `docs/PRESETS.md`.
- **Sounds, looks, transitions and filters are made by code**, not downloaded packs: the free sound/LUT/overlay sites either need keys, have per-file licences, or forbid redistributing the files. Code-made means no licence doubt, a few KB of APK, and works offline.
- **Fonts from Google Fonts** (OFL 1.1 / Apache 2.0), with their licence texts inside the APK (`assets/licenses/`).
- **Transitions sit on cuts in output time** (`plan.transitions`, model shared with the reference learner) and move the whole frame; flashes/dips/glitch bars draw over everything. Each transition adds its own sound, kept in step when transitions change (`AutoPresets.withTransitions`).
- **AI edits:** with no learned style, Edi adds transitions to the real cuts between shots (not every jump cut) at a pace that fits the style's energy. A learned style brings its own.
- **No yellow captions.** All library caption styles are white by default; a few have a non-yellow highlight you can pick.

## Copying reference edits exactly (Dec 2026)
- Captions are read on every frame (3 a second). The font and weight are matched by drawing the words read in every font of the preset library (Montserrat at 500 to 900) and comparing shape and ink; the matched drawing also gives the true letter size. Outline thickness is matched the same way (dark-edge-to-fill ratio), a shadow is told apart from an outline by sitting below the letters, two-line captions are stacked, and frames in a row show how captions come in (one word at a time, pop, slide or nothing) and how the said word stands out (colour, box, bigger). White by default; a highlight colour only when the references show one.
- Transitions are read from ~10 frames around each cut (flash, dip to black, whip, zoom, dissolve, plain cut) and stored as preset-library ids; AI edits use them on the same share of cuts.
- Pop-up words (text mid-video that isn't captions, title, ending or a watermark) and sound effects (bursts of high sound on cuts, zooms, pictures and pop-ups, sorted into whoosh / swipe / pop by length) are learned per moment type. Music is still not learned.
- Speed ramps are not learned.
- Before an AI edit, five quick questions (energy, how tight, pictures and pop-ups, caption size, title) nudge the learned style for that edit only; "Like my style" changes nothing.

## My style, and cutting on the real sound (2026-12-23)
- The owner showed one of Edity's edits next to the same clip edited the way they want it. "My style" (`style/MyStyle.kt`) is that second video measured frame by frame, plus their written rules. It's built in and the default. The other choices: copy one reference video, or mix them all. Each keeps its own file, so fixes don't leak between them.
- Whisper can drop a repeated phrase without a trace. `plan/Speech.kt` finds the voice in the sound itself, `plan/Relisten.kt` listens again to any speech that has no words, and cuts land where the voice stops, not where whisper guessed.
- Reference videos are read on every frame (`style/FrameWalk.kt`), not 3 a second, so quick cuts, photo groups and shot sizes are seen. Saved studies from before are redone.
- Every cut changes the shot size with the eyes held in place (`look/Framing.kt`), which hides the jump cut.
- No key store: the app has no keys, so the encrypted settings library is gone.
- CI runs a real edit and export on an emulator (`ci/`), with a computer voice and drawn pictures. Never commit the owner's footage.

## Photos from the web, and everything on the timeline (2026-12-23)
- **Picked by hand first.** `assets/photos.json` lists 623 real photos over 90 everyday topics (`extras/PhotoTopics.kt`), each one looked at, with its licence and author. The pictures themselves are fetched when needed. AI edits use the list before searching.
- **Live search can return harmful pictures.** A search for "quran" on Openverse gave hateful text cards, and "prayer beads" gave other religions' statues. So an edit never searches for faith topics: those come from the hand-picked list only (no faces in prayer). For other topics an edit only searches collections with their own quality check (StockSnap, and Unsplash's CC0 photos on Wikimedia Commons). Searching by hand uses both libraries, and Wikimedia only for faith words.
- Wikimedia sometimes answers "too busy" inside a normal reply. That is asked again and never remembered as "no photos".
- **The AI's photos, title, captions and sounds are rows on the timeline.** Tap one to swap, move, trim, reword or delete it. A group of photos moves together (`edit/PhotoOps.kt`).
- **Edits and exports carry on in the background** (`edit/KeepGoing.kt`, a foreground service with a progress notification).
- **Speed.** Each clip has a speed (0.5x to 3x in the sheet) and the voice keeps its pitch. Everything placed on the clip stays on its moment (`TimelineOps.speed`). Sped-up clips are capped at 60 frames a second. Speed ramps inside a clip are still not done, and speeds are not learned from references.
- "Remove pauses" now moves text, photos, zooms and the title with the footage.

- **Edity has its own gallery.** On the owner's Honor (MagicOS 10) Android's photo picker never showed, so adding videos did nothing. `data/Gallery.kt` and `ui/components/GalleryPicker.kt` read the phone's own list instead. It needs the "Photos and videos" permission; with "Allow all" the original is used in place, otherwise it's copied. "Files" stays as a way round, and so does Share.

## Cleaner voice, the quick check, and First light (2026-12-24)
- **Background noise is taken out on the phone** with DeepFilterNet 3 (`audio/VoiceCleaner.kt`, Apache 2.0, inside the app, no download). Each spoken clip of up to 10 minutes gets a cleaned voice file next to it. The picture keeps its own file; the preview and the export swap the sound in. The model always answers 1,440 samples late, and that is cut off the front. The library's own small model isn't used: it jumps between two delays, which makes a voice stutter by 20 ms, so the project's full model takes its place (`res/raw/deep_filter_mobile_model`, 8 MB, same size). It leaves a trace of room sound (36 dB limit) so the voice doesn't turn hollow.
- **The quick check.** Asked how much they want to do themselves, the owner said "quick check, then post". An AI edit now opens as a page to read (`edit/Check.kt`, pure and tested; `ui/editor/QuickCheck.kt`). It underlines words that may be clipped, pauses that are still long and lines said twice. The timeline is one tap away ("Edit more").
- **First light.** The whole app moved from cold blue-black to warm near black, a dawn sky at the moments that matter and the serif of the owner's titles. See `docs/DESIGN.md`.
