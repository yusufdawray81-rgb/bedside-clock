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
  pickClips: {
    cheeky: ["Hand over the clips. Bad takes welcome.", "Pick your clips. All the messy ones too."],
    quiet: "Pick one or more video clips.",
  },
  pickFormat: {
    cheeky: ["Tall or wide? Choose your fighter."],
    quiet: "Choose a format.",
  },
  pickStyle: {
    cheeky: ["What are we feeling today?"],
    quiet: "Choose a style.",
  },
  copying: {
    cheeky: ["Tucking your clips in. They never leave your phone."],
    quiet: "Copying clips into the app.",
  },
  gettingSound: {
    cheeky: ["Pulling out the sound. Your hair looks great, by the way."],
    quiet: "Getting the sound from your clips.",
  },
  listening: {
    cheeky: ["Listening… yes, I heard that 'umm'.", "Listening. Every. Single. Word."],
    quiet: "Transcribing.",
  },
  pacing: {
    cheeky: ["Free AI needs a breather. Back in under a minute."],
    quiet: "Waiting for the free limit (10 requests a minute).",
  },
  heard: {
    cheeky: ["Got every word. Tap one, I dare you."],
    quiet: "Transcript ready. Tap a word to jump to it.",
  },
  noSpeech: {
    cheeky: ["I heard… nothing. Is this a mime video?"],
    quiet: "No speech found in these clips.",
  },
  noKey: {
    cheeky: ["I need ears first. Add GROQ_API_KEY in Vercel, then redeploy."],
    quiet: "GROQ_API_KEY is missing. Add it in Vercel, then redeploy.",
  },
  badKey: {
    cheeky: ["Groq didn't like that key. Check GROQ_API_KEY in Vercel."],
    quiet: "Groq rejected the key. Check GROQ_API_KEY in Vercel.",
  },
  noPasscode: {
    cheeky: ["Lock the door first. Add APP_PASSCODE in Vercel so strangers can't use up your free AI."],
    quiet: "APP_PASSCODE is missing. Add it in Vercel, then redeploy.",
  },
  offline: {
    cheeky: ["No internet. Even the sun needs signal."],
    quiet: "No internet connection.",
  },
  hiccup: {
    cheeky: ["Something tripped. Not me, obviously. Try again?"],
    quiet: "Something went wrong. Try again.",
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
