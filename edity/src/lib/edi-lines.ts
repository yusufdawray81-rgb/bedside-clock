// Edi's voice: short, cheeky, plain. Never mean. Quiet mode swaps jokes for plain text.

type Line = { cheeky: string[]; quiet: string };

export const LINES = {
  homeEmpty: {
    cheeky: [
      "No videos yet. I'm a sun with nothing to shine on.",
      "Empty in here. Hand me some clips and watch me work.",
      "Zero projects. Let's fix that before I get bored.",
    ],
    quiet: "No projects yet. Tap New video to start.",
  },
  homeBack: {
    cheeky: [
      "Back again? Let's make something that slaps.",
      "Hey Yusuf. Ready to cut the boring bits?",
      "Sun's up. Clips in. Let's go.",
    ],
    quiet: "Pick a project or start a new video.",
  },
  locked: {
    cheeky: ["Secret word first. I don't edit for strangers."],
    quiet: "Enter the passcode to continue.",
  },
  wrongPass: {
    cheeky: ["Nope. Nice try though."],
    quiet: "Wrong passcode.",
  },
  outOfBreath: {
    cheeky: ["The free AI is out of breath. Give it a minute."],
    quiet: "The AI service is busy or out of free quota. Try again shortly.",
  },
  comingSoon: {
    cheeky: ["I'm still learning this trick. Next phase, promise."],
    quiet: "This part isn't built yet.",
  },
  cleared: {
    cheeky: ["Squeaky clean. Like it never happened."],
    quiet: "All local data cleared.",
  },
} satisfies Record<string, Line>;

export type LineKey = keyof typeof LINES;

/** Picks a line. `seed` keeps the choice stable between renders. */
export function ediSays(key: LineKey, quiet: boolean, seed = 0): string {
  const line: Line = LINES[key];
  if (quiet) return line.quiet;
  return line.cheeky[Math.abs(seed) % line.cheeky.length];
}
