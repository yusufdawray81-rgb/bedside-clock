# AI video editing: what the best editors do (researched 2026-12-19)

What the leading AI editors offer in late 2026, what Edity already had, and what this update adds. Sources at the bottom.

| What the best editors do | Who's known for it | Edity |
| --- | --- | --- |
| Cut silences, ums and retakes automatically | Descript, CapCut, Gling, FireCut | Had it (on-device whisper + clean cut) |
| Animated word-by-word captions | Submagic, Captions, CapCut | Had it, in your learned look |
| Auto zooms / punch-ins on emphasis | Submagic, Captions | Had it, eyes stay still |
| B-roll / stock pictures on key words | Submagic, Opus Clip | Had it (Unsplash, placed like your references) |
| Learn a creator's style from examples | (rare: most use templates) | Had it: learns from your reference videos and your fixes |
| Studio sound / loudness to -14 LUFS | Descript, Adobe Podcast | Had it (gate, high-pass, -14 LUFS, limiter) |
| **Edit video by editing the text** | Descript, Riverside, CapCut "edit by transcript" | **New: Script tool** |
| **Find the best clips in a long video** (virality score) | Opus Clip, Vizard, Klap | **New: "Find the best clips"** |
| **Start from the gallery's Share button** | CapCut, Edits (Meta) | **New: Share to Edity** |
| **Auto-reframe wide video to vertical** | Opus Clip, CapCut, Premiere | **New: crop follows your face** |
| AI voice clone, AI avatars, eye-contact fix | Descript, HeyGen, Captions | Not added: needs cloud models or would send your face/voice off the phone |
| Text-to-video generation | Runway, Veo, Sora | Not added: it isn't editing your own footage |

## How the clip finder scores a moment

Clip finders score four things (Opus Clip calls them hook, flow, value and trend). Edity does the first three on the phone from the transcript:

- **Hook (first sentence):** a question, a strong opener ("here's", "the biggest mistake", "most people", "how to"), a number, or "you". Clips that start mid-thought ("and", "so", "that's why") lose points because they don't stand on their own.
- **Flow:** ends on a finished sentence, few ums and retakes.
- **Value / energy:** lively words-per-second pace and punchy words (numbers, "!").
- **Length:** 20 to 60 s, best around 35 s, the sweet spot for Shorts, Reels and TikTok.

The top 3 moments that don't overlap are each cut, captioned, zoomed and given pictures in your learned style, and saved as their own projects.

## Sources

- Opus Clip, "12 Best AI Video Editors in 2026": https://www.opus.pro/blog/best-ai-video-editors
- Opus Clip help, "Virality score": https://help.opus.pro/docs/article/virality-score
- Buffer, "The 11 Best AI Video Editors in 2026": https://buffer.com/library/ai-video-tools/
- Riverside, "Best AI video editor": https://riverside.com/blog/best-ai-video-editor
- Metricool, "AI Video Editor Trends in 2026": https://metricool.com/ai-video-editor-trends/
- Opus Clip, "The Anatomy of a Viral TikTok in 2026": https://www.opus.pro/blog/anatomy-of-a-viral-tiktok-2026

## Update, 2026-12-23: why AI edits feel wrong

- **Timeline-Bench** (https://arxiv.org/abs/2609.35143): on 56 real jobs the best agent finishes 26.8%, the average 14.0%. Most failures are quality only: agents check for defects, not craft. They change shots 0.72x as often as people and hold still shots 1.5x longer. So Edity's default is one person's measured style, not general advice.
- **Cut on sound, not on transcripts** (https://github.com/vargHQ/skills, https://github.com/ThomasPraun/frameshell ADR 0003): transcripts miss pauses and place word edges off by enough to clip speech.
- **Learning one person's taste** (PRELUDE, https://arxiv.org/abs/2404.15269): infer preferences from their corrections to your drafts. Edity compares its edit with the exported one.
- The usual pacing numbers are practice, not proof; none we found was tested on viewers.
