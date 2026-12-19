# Edity design language

Read this before building or changing any screen. Then check the screen against it.

## Genre

**Quiet**, with one **character**. People open Edity to get a video done, so the
screens stay calm and the video is always the biggest thing. Edi the sun is the
one thing nobody else has: Edi lives next to the timeline in Normal editing,
reacts to what you do and helps. If Edi were deleted, editing would feel like
every other editor.

## Colour

| Token | Hex | Use |
|---|---|---|
| Background | `#0B0D12` | Every screen |
| Surface | `#161A22` | Tracks, sheets, the tab bar |
| Surface high | `#232935` | Selected tab, pressed rows |
| Line | `#2E3542` | Dividers, empty track outlines |
| Text | `#F4F1EA` | Titles and body |
| Muted | `#8A93A3` | Labels, times, sizes |
| **Gold** | `#F5B82E` | The one accent: the main action on a screen, what's selected, the playhead's grip, sound waves |
| Danger | `#FF6B5E` | Delete only |
| Orange | `#FF8A3D` | Edi's glow only |

No gradients except Edi's glow. No emoji doing a designer's job.

## Type, icons, spacing, corners

- One font: Nunito (bundled). Weight and size make the hierarchy.
- One icon set: Material Symbols Rounded.
- Spacing: 4 / 8 / 16 / 24 / 32.
- Corners: 12 dp for cards, tiles, tracks and sheets. Buttons are pills.

## Motion

Springs that settle, never linear slides. Only things that change move.
Numbers (time, export progress) count rather than jump.

## Layout

- Bottom tab bar (floating pill): Projects, AI editing, Normal editing.
- Projects: 3-column grid of 9:16 covers, name, then "age · size" in muted.
  The + button (gold, rounded square) sits bottom right.
- Editor: top bar (close, project name, 1080p, Next), the 9:16 preview,
  a control row (play, time, undo, redo), the timeline with a fixed playhead
  in the middle, then the tool row along the bottom.

## Voice

Short, warm and specific, like a friend who edits. Examples:

- Empty Projects: "Nothing here yet. Tap + and pick your clips."
- Export done: "Saved to your gallery. Go post it."
- Error: "I couldn't open that clip. Was it moved or deleted?"
- Reference videos: "Show me videos you love. I'll learn how they're edited."
- Split too close to the edge: "Move a bit further in to split here."

## Designed moments

- **Empty:** Edi with one line and one action.
- **Error:** says what happened and what to try, in Edi's voice.
- **Win:** after export, Edi celebrates and the Share button is right there.
