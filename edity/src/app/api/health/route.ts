import { NextResponse, connection } from "next/server";

// Tells the app which AI provider is configured and which keys exist.
// Never returns the keys themselves.
export async function GET() {
  await connection(); // read env at request time, not build time
  return NextResponse.json({
    provider: process.env.EDIT_LLM_PROVIDER ?? "groq",
    keys: {
      groq: Boolean(process.env.GROQ_API_KEY),
      gemini: Boolean(process.env.GEMINI_API_KEY),
      pexels: Boolean(process.env.PEXELS_API_KEY),
      unsplash: Boolean(process.env.UNSPLASH_ACCESS_KEY),
      anthropic: Boolean(process.env.ANTHROPIC_API_KEY),
    },
    passcode: Boolean(process.env.APP_PASSCODE),
  });
}
