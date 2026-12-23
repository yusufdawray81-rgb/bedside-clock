# Edity design language

Read this before building or changing any screen. Then check the screen against it.

## Genre

**Quiet**, with one **character**. People open Edity to get a video done, so the
screens stay calm and the video is always the biggest thing. Edi the sun is the
one thing nobody else has: Edi lives next to the timeline in Normal editing,
reacts to what you do and helps. If Edi were deleted, editing would feel like
every other editor.

## Colour

Dark with one gold accent. Values live in `ui/theme/Theme.kt` (`EdityColors`); use those, never a raw hex.

- **Navy** (near black) is every screen, **Surface** a grouped card, **SurfaceHigh/SurfaceTop** what sits on it, **Sheet** a bottom sheet.
- **Gold** is the main action, what's selected and the playhead. One gold button per screen.
- **Danger** is for delete only. No gradients except Edi's glow. No emoji doing a designer's job.

## Type, spacing, corners

- One font: Inter, with its display cut for titles. Large title on each tab, headline for groups, body, caption.
- Spacing and springs come from `EditySpace` and `Motion`. Touch targets are at least 44 dp.

## Parts

Build screens from `ui/components/Kit.kt`: `LargeTitle`, `Group` + `GroupRow` (settings-style lists), `Segmented`,
`Pill`, `EditySheet` + `SheetTitle`, `GoldBar`, `EditySlider`, `RoundButton`.
Settings save as you change them; there is no Save button.

## Motion

Things answer the finger at once (`Modifier.press`), then settle on a spring that can be interrupted. Haptic ticks on
snaps and picks. Only things that change move. The system's "remove animations" setting is respected by the platform.

## Layout

- Floating glass tab bar: Projects, AI editing, Normal editing. Content scrolls under it.
- Projects: 3-column grid of 9:16 covers. Delete is instant, with Undo.
- Editor: top bar (back, name, Export), the preview as big as it can be, a control row, the timeline with clips on
  top and layers and sounds below, then the tools. Edi sits over the preview.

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
