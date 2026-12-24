# Edity design language

Read this before building or changing any screen. Then check the screen against it.

## Genre

**First light**: the hour before sunrise, when the owner's day (and most of the videos) starts. **Quiet**, with one **character**. People open Edity to get a video done, so the
screens stay calm and the video is always the biggest thing. Edi the sun is the
one thing nobody else has: Edi lives next to the timeline in Normal editing,
reacts to what you do and helps. If Edi were deleted, editing would feel like
every other editor.

## Colour

Dark with one gold accent. Values live in `ui/theme/Theme.kt` (`EdityColors`); use those, never a raw hex.

- **Navy** (warm near black) is every screen, **Surface** a grouped card, **SurfaceHigh/SurfaceTop** what sits on it, **Sheet** a bottom sheet.
- **Gold** is the main action, what's selected and the playhead. One gold button per screen.
- **The dawn sky** (`ui/components/Dawn.kt`) is the one rich thing, and belongs to moments: home, AI editing, first start, the progress screen (Edi rises as the edit gets done) and the top of the quick check. Never behind a tool or a form.
- **Danger** is for delete only. No emoji doing a designer's job.

## Type, spacing, corners

- Titles are Instrument Serif, lowercase, like the titles in the owner's own videos. Everything you read or press is Inter.
- Spacing and springs come from `EditySpace` and `Motion`. Touch targets are at least 44 dp.

## Parts

Build screens from `ui/components/Kit.kt`: `LargeTitle`, `Group` + `GroupRow` (settings-style lists), `Segmented`,
`Pill`, `EditySheet` + `SheetTitle`, `GoldBar`, `EditySlider`, `RoundButton`.
Settings save as you change them; there is no Save button.

## Motion

Things answer the finger at once (`Modifier.press`), then settle on a spring that can be interrupted. Haptic ticks on
snaps and picks. Only things that change move. The system's "remove animations" setting is respected by the platform.

## Layout

- Flat tab bar: Projects, AI editing, Normal editing.
- Projects (home): the sky, one button to start an edit, then a 2-column grid of 9:16 covers. Delete is instant, with Undo.
- Quick check (after every AI edit): the video small on top, the script below as a page to read. Cuts are crossed out, photos sit where they appear, a gold underline marks what's worth a look. Tap anything to change it; one button saves.
- Editor: top bar (back, name, Export), the preview as big as it can be, a control row, the timeline with clips on
  top and layers and sounds below, then the tools. Edi sits over the preview.

## Voice

Short, warm and specific, like a friend who edits. Examples:

- Empty Projects: "Your edits will be here. Pick a video of you talking and I'll cut the pauses, add captions and find photos for what you say."
- Export done: "Saved to your gallery. Go post it."
- Error: "I couldn't open that clip. Was it moved or deleted?"
- Reference videos: "Show me videos you love. I'll learn how they're edited."
- Split too close to the edge: "Move a bit further in to split here."

## Designed moments

- **Empty:** Edi with one line and one action.
- **Error:** says what happened and what to try, in Edi's voice.
- **Win:** after export, Edi celebrates and the Share button is right there.
