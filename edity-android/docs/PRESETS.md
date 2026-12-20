# Free presets in Edity

Everything here is built into the APK, works offline, needs no account or API
key, and can be used in posted videos with no credit. The list lives in code in
`app/src/main/java/com/dawray/edity/presets/PresetLibrary.kt`; the editor's
pickers and the AI editor both read it.

## What ships

| Kind | Count | Where in the editor | Made from |
|---|---|---|---|
| Sound effects | 23 (whoosh, soft whoosh, swipe, riser, bass drop, pop, bubble, click, tap, typing, boom, hit, punch, glitch, record scratch, ding, sparkle, cha-ching, notification, wrong, camera shutter, tick tock, heartbeat) | Sound FX, grouped Moves / Pops / Hits / Rewards / Moments | Synthesised by `audio/Sfx.kt` on the phone |
| Caption styles | 5 classic + 16 library (Punch, Punch green, One word, Comic, Gamer, Word box, Podcast, Karaoke, Bubble, Cinema, Elegant, Marker, Typewriter, Neon, Retro, Minimal) | Captions | Edity's own caption looks; white text by default, no yellow anywhere |
| Transitions | 11 (flash, dissolve, dip to black, zoom in, zoom out, whip left/right, shake, spin, glitch, blur zoom) | Transitions: on every cut, at the playhead, or "Edi picks" | `presets/TransitionMath.kt` + `render/PresetEffects.kt`; each plays its own sound |
| Film looks (overlays) | 6 (film grain, light leak, vignette, VHS, dust, cinema bars) | Looks | Drawn by `LooksPainter` in `render/PresetEffects.kt` |
| Filters (LUT-style looks) | 18 (8 earlier + teal & orange, golden hour, moody, clean bright, cinematic, retro, bleach, matte, punchy, cold blue) | Filters | Colour matrices in `look/ColorGrade.kt` (gain + lift per channel, like a simple LUT) |
| Fonts | 22 (17 bundled files + 4 system + Montserrat asset) | Text tool and caption styles | Google Fonts, OFL 1.1 or Apache 2.0 |

## Licences

- **Sound effects, transitions, film looks, filters, caption styles:** written
  for Edity, so there's no third-party licence at all.
- **Fonts:** files from Google Fonts. Licence texts and each font's copyright
  ship inside the APK in `assets/licenses/` (`FONTS.txt`, `OFL-1.1.txt`,
  `Apache-2.0.txt`), as both licences ask. Apache 2.0: Luckiest Guy, Permanent
  Marker. OFL 1.1: all the others (Anton, Archivo Black, Bangers, Bebas Neue,
  Bungee, Caveat, Inter, Lilita One, Montserrat, Nunito, Oswald, Pacifico,
  Playfair Display, Poppins, Righteous, Titan One). OFL and Apache both allow
  bundling in an app and using the fonts in videos; OFL only forbids selling the
  font files on their own.

## Libraries looked at, and why most weren't bundled

The owner's rules: free, no API keys, no credit trouble (CC0 / public domain or
OFL; no NC, no SA), and works offline.

| Library | Licence | Verdict |
|---|---|---|
| Google Fonts | OFL / Apache 2.0 | **Used** for fonts. Files fetched from fonts.gstatic.com as static TTFs. |
| Kenney audio packs (kenney.nl) | CC0 | Best CC0 sound pack, but mostly game UI sounds (few video whooshes/risers) and its site isn't reachable from the build machine; GitHub copies are unofficial, so provenance can't be checked. Not bundled. |
| Freesound | Mixed per sound (CC0, BY, BY-NC) | Downloads need an account / API key and each sound has its own licence. Ruled out (no keys). |
| Pixabay sounds / Mixkit / Uppbeat | Own licences | Free to use in videos, but their licences forbid redistributing the files themselves (an app bundle is redistribution). Ruled out. |
| Sonniss GDC bundles | Royalty-free, own licence | Use in productions is allowed, redistribution as raw files isn't. Ruled out. |
| Free LUT packs (.cube) | Usually "free for personal/commercial use", rarely a real open licence | Unclear licences. Edity's preview path is a colour matrix, so the looks are built as matrices instead, which keeps preview and export identical. |
| Light-leak / grain stock clips | Mostly own licences, large files | Would add tens of MB and licence doubt. Drawn in code instead (a few KB). |

So the sounds, looks, transitions and filters are made by Edity's code: that's
the only way to be 100% sure about the licence, they cost almost nothing in APK
size, and every one of them can be tuned.

## For the AI editor

- `PresetLibrary.catalog()` lists every id in a few lines for Edi's on-device model.
- `PresetLibrary.nearestCaption(look)`, `nearestFilter(grade)` and
  `nearestTransition(kind)` map what the reference learner sees to the closest preset.
- `AutoPresets` picks transitions for an energy level (0 calm to 1 hype) and
  keeps transition sounds in step with the transitions. The AI edit uses it
  only when there's no learned style; a learned style brings its own transitions.
- Ask Edi: "add transitions", "glitch transitions", "remove the transitions",
  "add a light leak", "make it look vintage", "no grain", "comic captions",
  "teal and orange filter".

## Limits

- One video stream plays at a time, so a true cross-dissolve (two shots mixed)
  isn't possible yet: "Dissolve" is a soft half-dip through dark.
- Inter ships as a fixed ExtraBold (no variable Inter was reachable); Montserrat
  stays the variable font.
