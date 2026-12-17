# Edity — Build Spec for Claude Code

> Hand this whole file to Claude Code. Save it in the repo root as `EDITY_BUILD_SPEC.md` and say:
> "Read EDITY_BUILD_SPEC.md and build Edity phase by phase. Stop after each phase so I can test it on my phone."

---

## 1. What we are building

**Edity** is a free, phone-first AI video editor **web app** (installable PWA). It turns raw talking-to-camera clips into a finished, captioned video in **under 5 minutes of hands-on time**.

- **Only user:** Yusuf (@yusuf_builds). No accounts, no payments, no multi-user.
- **Device:** Android phone browser (Chrome). **There is no computer.** Everything must work and be testable from a phone.
- **Budget:** **R0/month.** Free tiers only. Never add a paid service without asking.
- **Mascot:** **Edi**, a cheeky, funny sun who guides every step.
- **Inspiration:** Cobble (iOS) — best-take first cuts, a "style card", a "Why?" button on every AI edit, plain-language edits, and a full timeline underneath.

### Golden rules
1. **The AI never touches pixels.** It returns an **Edit Plan (JSON)**. The app shows the plan on a timeline and renders it. Every AI change is a plan change → explainable and undoable.
2. **Footage stays on the phone.** Only audio chunks, small still frames and text go to AI APIs.
3. **Ask, don't guess.** If the AI is unsure (e.g. two equally good takes), Edi asks with 2–3 tap options.
4. **One main button per screen.** Big tap targets, mobile first, works one-handed.
5. **API keys live on the server only** (Next.js route handlers). Never ship keys to the browser.

---

## 2. Tech stack (all free)

| Layer | Choice | Notes |
|---|---|---|
| Framework | **Next.js (App Router) + TypeScript + Tailwind** | Deployed on **Vercel Hobby** (free). PWA manifest + service worker so it installs to the home screen. |
| State | Zustand (or React context) | Undo/redo stack built on Edit Plan history. |
| Local storage | **IndexedDB** (via `idb`) for projects + plans; **OPFS** for video files | Nothing stored on a server. |
| Transcription | **Groq Whisper API** (free tier), `timestamp_granularities: ["word","segment"]` | Extract audio in-browser → 16 kHz mono, low bitrate → **chunk to < 4 MB** (Vercel function body limit is 4.5 MB) → transcribe each chunk via `/api/transcribe` → stitch with time offsets. |
| Edit brain (LLM) | **Provider adapter**: Groq (free LLM) **or** Gemini Flash (free tier), chosen by env var `EDIT_LLM_PROVIDER` | Must be trivially swappable to Claude later (`anthropic` provider stub included, unused). Use JSON / structured output; validate with **Zod**; retry once on invalid JSON. |
| Style learning | **Gemini (free tier)** with images | Browser extracts ~1 frame/sec (max ~40 frames, 512px JPEG) + transcript from reference videos → `/api/style/learn` → returns a Style Card JSON. |
| Stock media | **Pexels API** (photos + videos) and **Unsplash API** (photos) | Real media only. **Never AI-generated images.** Respect attribution requirements. |
| Rendering | **In-browser via WebCodecs** using **Mediabunny** (decode/encode/mux MP4); compositing on `OffscreenCanvas` | Hardware H.264 encode on the phone. **Fallback:** FFmpeg.wasm if WebCodecs fails. Run in a Web Worker. Use the Screen Wake Lock API during renders. |
| Audio | Web Audio API: loudness measured (EBU R128 / LUFS) and gain to **-14 LUFS**; simple noise reduction (RNNoise WASM or a noise gate + high-pass) | |

**Env vars** (Vercel project settings): `GROQ_API_KEY`, `GEMINI_API_KEY`, `PEXELS_API_KEY`, `UNSPLASH_ACCESS_KEY`, `EDIT_LLM_PROVIDER` (`groq` | `gemini` | `anthropic`), optional `ANTHROPIC_API_KEY`, and `APP_PASSCODE` (a simple passcode gate so strangers can't burn the free quotas).

**Free-tier protection:** cache every AI result in IndexedDB keyed by input hash; show remaining-quota errors in Edi's voice ("The free AI is out of breath. Try again in a bit."); never loop retries.

---

## 3. Core data model

```ts
type Project = {
  id: string; name: string; createdAt: number;
  format: "short_9x16" | "youtube_16x9";
  clips: Clip[];                 // raw files in OPFS
  transcript: Word[];            // stitched, project timeline time
  styleCardId: string;
  plan: EditPlan;                // current
  history: EditPlan[];           // undo stack
};

type Clip = { id: string; opfsPath: string; durationSec: number; width: number; height: number };
type Word = { clipId: string; text: string; start: number; end: number; confidence?: number };

type EditPlan = {
  version: number;
  segments: Segment[];           // ordered keep ranges = the cut
  captions: CaptionLine[];
  hook?: { text: string; start: number; end: number };
  zooms: Zoom[];
  overlays: Overlay[];           // stock photos / b-roll
  chapters?: { title: string; start: number }[];  // YouTube only
  audio: { targetLufs: -14; denoise: boolean };
  decisions: Decision[];         // every AI choice, for the "Why?" button
};

type Segment = { id: string; clipId: string; in: number; out: number };
type CaptionLine = { id: string; words: { text: string; start: number; end: number }[] };
type Zoom = { id: string; start: number; end: number; scale: number; anchor: "face" | "center" };
type Overlay = { id: string; kind: "photo" | "video"; src: string; credit: string; start: number; end: number; layout: "cluster" | "full" | "pip" };
type Decision = { id: string; targetId: string; kind: "cut" | "take" | "zoom" | "overlay" | "caption" | "hook" | "chapter"; reason: string };

type StyleCard = {
  id: string; name: string;      // e.g. "Yusuf default", "Dan Martell", "Faith calm"
  captions: { font: string; sizePct: number; color: string; highlightColor: string; stroke: boolean; wordsPerLine: number; animation: "pop" | "karaoke" | "none"; yPct: number };
  hook: { enabled: boolean; yPct: number; maxWords: number };
  pace: "fast" | "medium" | "calm";        // max pause kept, e.g. 0.15s / 0.3s / 0.5s
  zooms: { frequency: "every_sentence" | "key_words" | "rare"; scale: number };
  overlays: { frequency: "high" | "medium" | "low"; layout: "cluster" | "full" | "pip" };
  safeZone: { x: [0.13, 0.87]; y: [0.15, 0.85] };
  notes: string[];                         // plain-language rules, editable, shown as "style card lines"
};
```

---

## 4. Yusuf's default style card (seed this)

- Title **hook at the top** of the frame.
- **Captions just below the face**, in the **same spot the whole video**.
- Every caption, photo and text inside the **safe zone: 13–87% of width, 15–85% of height**. Nothing in the right edge (TikTok/Reels buttons) or the bottom strip.
- **Eyeline stays at the same height** across zooms and cuts (zoom anchored to the face).
- **Stroke on captions** when the background is busy.
- Pauses cut; audio cleaned to **-14 LUFS**.
- **Small clusters of real stock photos** pop in, timed to the caption that mentions them.
- Overall feel: Dan Martell-style — punchy, clear, motivational, with Yusuf's own twist.

Also seed two presets: **"Dan Martell"** (fast, punchy, frequent zooms, bold pop captions) and **"Faith calm"** (calm pace, soft captions, few zooms, gentle photo fades).

---

## 5. Features and acceptance criteria

### 5.1 Import
- Pick multiple clips from the phone (`<input type="file" accept="video/*" multiple>`), copy into OPFS, read metadata.
- Choose format: **Short (9:16)** or **YouTube (16:9)**. Choose a style card.
- ✅ 10 clips totalling 5 minutes import on an Android phone without crashing.

### 5.2 Transcribe
- Extract audio per clip in a worker → chunk < 4 MB → `/api/transcribe` → word timestamps → stitch.
- ✅ Every word has start/end; a 15-minute video transcribes in chunks with correct offsets.

### 5.3 Best-take picker + silence/filler cut
- Group repeated lines across clips (fuzzy text match); LLM picks the best take (fewest fillers, no stumble, complete sentence, best confidence). Every sentence must play **in full**.
- Cut pauses longer than the style's pace threshold; cut "um/uh/like" fillers; never cut mid-word (pad 40–80 ms).
- If two takes are equally good → Edi asks: "Take 2 or take 4? Both slap." with preview buttons.
- ✅ Each cut has a `Decision` with a one-line reason.

### 5.4 Style match ("edit it like this")
- **Upload reference videos** → extract frames + transcript → Gemini returns a Style Card → user can rename/edit lines → saved.
- **Presets** selectable at import.
- (Later, not v1: paste a TikTok/Instagram link.)
- ✅ Learned card renders a visibly similar caption style, pace and zoom rhythm.

### 5.5 Captions + hook
- Word-by-word animated captions per the style card, fixed position, inside the safe zone, max words per line respected.
- LLM writes 3 hook options from the script; default = best one; tap to pick or edit.
- ✅ No caption or hook ever leaves the safe zone (add a unit test that checks bounding boxes).

### 5.6 Auto zoom
- Punch-in zooms on key words / sentence starts per style frequency, anchored so the **eyeline stays level** (face detection via the browser's FaceDetector API or MediaPipe Face Detection WASM; fallback: center-upper third).
- ✅ Eyeline Y varies < 3% of frame height across zooms.

### 5.7 Stock photos / B-roll
- LLM picks 1–3 search phrases per visual moment → Pexels/Unsplash → user can swap any photo with one tap ("Try another").
- Photos appear in small clusters, timed to the caption that mentions them, inside the safe zone, never covering the face in shorts.
- ✅ Credits stored per overlay; no AI images anywhere.

### 5.8 "Why?" + undo
- Tap any cut, zoom, overlay, caption or hook → sheet shows the `Decision.reason` + "Undo just this".
- Global undo/redo via plan history.

### 5.9 Ask to edit
- Ask bar (Edi's face on it). User types e.g. "make the captions bigger", "cut the intro", "fewer photos", "more zooms in the middle".
- LLM receives the current plan + style card + request → returns a **plan patch** (JSON Patch or a typed diff) + a one-line summary. App applies it, adds to history, shows "Undo".
- If the request is ambiguous → Edi asks a quick question with options.
- ✅ 10 example requests (in tests) produce valid patches.

### 5.10 Manual timeline
- Horizontal timeline: segments, captions track, overlay track. Trim handles, drag to reorder, tap caption to edit text, split at playhead.
- Live preview player that plays the plan (canvas-based) without rendering.

### 5.11 Long YouTube edit (16:9)
- Same pipeline as shorts on a ~15-minute video: cuts, retakes, captions, zooms, B-roll.
- **Chapters:** LLM proposes chapter titles + timestamps; copy-to-clipboard for the YouTube description.
- **Auto-clip shorts:** LLM finds the 3–6 best moments (strong hook, standalone, 20–60 s), each becomes a new 9:16 Short project using the default style card, with face-centred reframing.
- ✅ A 15-minute edit renders on the phone (screen kept awake) and the shorts appear as new projects.

### 5.12 Export
- Render in a Web Worker with Mediabunny/WebCodecs → 1080p H.264 MP4 (9:16 1080×1920 or 16:9 1920×1080, 30 fps) → download / Web Share API to TikTok/Instagram.
- Progress screen with Edi (rays spin faster as it finishes) + cheeky lines.
- ✅ A 60 s short renders in < 2 minutes on a mid-range Android phone.

---

## 6. Screens

1. **Home** — Edi waves; "New video" button; list of projects (thumbnail, name, status).
2. **New video** — pick clips → pick format → pick style (default / presets / "Learn from my reference videos").
3. **Working** — Edi progress screen with steps ticking off: Listening… Picking best takes… Cutting the awkward bits… Adding captions… Finding photos…
4. **Editor** — preview player on top, ask bar, timeline below, "Why?" chips on AI edits, Export button.
5. **Style cards** — list, edit lines in plain language, learn new from reference videos.
6. **Export** — progress, then Download / Share.
7. **Settings** — quiet mode (no jokes), AI provider shown, clear storage, passcode.

---

## 7. Edi (brand)

- **Look:** round sun with soft rays and a big grin; pushes sunglasses up when serious; bounces when an edit lands. Build as an SVG/Lottie-free CSS-animated component with states: `idle`, `thinking`, `working(progress)`, `happy`, `asking`, `oops`.
- **Palette:** warm yellow `#FFC53D`, orange `#FF8A1F`, cream background `#FFF8EC`, ink `#2B1D0E`. Rounded font (e.g. Nunito or Baloo 2).
- **Voice:** short, cheeky, plain. Never mean, never blocks work. Examples:
  - "Found your best 6 takes. The other 14? We don't talk about them."
  - "Bigger captions coming up. Your grandma will thank me."
  - "Cut 47 seconds of 'umm'. You're welcome."
  - Error: "The free AI is out of breath. Give it a minute."
- **Quiet mode** toggle replaces jokes with plain status text.

---

## 8. Build phases (stop after each for a phone test)

| Phase | Delivers | Done when |
|---|---|---|
| 0 | Repo, Next.js + Tailwind + PWA, Vercel deploy, passcode gate, Edi component, Home screen | Yusuf installs it to his home screen from the Vercel URL |
| 1 | Import → OPFS, audio extraction, chunked Groq transcription, transcript view | A real clip shows correct word timings |
| 2 | Edit Plan + best-take picker + pause/filler cuts + preview player + "Why?" + undo | First cut plays correctly in the preview |
| 3 | Style cards (seed default + presets), captions, hook, safe-zone tests | Captions look like Yusuf's style |
| 4 | Export with WebCodecs/Mediabunny (+ FFmpeg.wasm fallback), audio to -14 LUFS, wake lock | A 60 s short downloads and posts fine to TikTok |
| 5 | Ask-to-edit (plan patches), manual timeline | 10 plain-language requests work |
| 6 | Auto zoom with level eyeline, stock photos/B-roll | Zooms and photo clusters look right |
| 7 | Style learning from uploaded reference videos | A learned style card is saved and used |
| 8 | YouTube 16:9 edit, chapters, auto-clip shorts | Weekly video done in ≤ 15 min hands-on |

**Working rules for Claude Code:** write tests for the Edit Plan logic (cuts, safe zone, patch application); keep the LLM provider behind one interface; keep everything mobile-first; after each phase, give Yusuf a short plain-language list of what to test on his phone and the Vercel URL.

---

## 9. Success metrics
- Short: raw clips → exported in **≤ 5 minutes** hands-on.
- Weekly YouTube video: **≤ 15 minutes** hands-on.
- First cut accepted with **≤ 3 changes** in 8 of 10 videos.
- Running cost: **R0/month**.

## 10. Known risks
- Free AI tiers have small daily limits → cache results, batch requests, keep prompts small (send transcripts, not video).
- Phone rendering of a 15-minute 1080p video may take several minutes; keep the screen on; allow resume if the tab is closed.
- WebCodecs support varies by phone → detect and fall back to FFmpeg.wasm (slower).
- If free-only becomes a blocker, the cheapest upgrades are a paid AI key (e.g. Claude) or a small paid render server — ask Yusuf first.
