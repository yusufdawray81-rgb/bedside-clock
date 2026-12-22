import { NextResponse } from "next/server";
import { parseGroq } from "@/lib/transcript";

export const maxDuration = 60;

const MAX_BYTES = 4 * 1024 * 1024;
// Whisper tidies "um" and "uh" away unless the prompt shows that we want them.
const PROMPT = "Umm, so, uh, like, you know, hmm... okay, uh, let me, let me say that again.";

const fail = (error: string, status: number, extra: object = {}) =>
  NextResponse.json({ error, ...extra }, { status });

/** One audio chunk in, words with timings out. The Groq key never leaves the server. */
export async function POST(request: Request) {
  const key = process.env.GROQ_API_KEY;
  if (!key) return fail("no_key", 503);
  // Without a passcode anyone with the link could burn the free quota.
  if (process.env.NODE_ENV === "production" && !process.env.APP_PASSCODE) return fail("no_passcode", 503);

  const mime = request.headers.get("content-type") ?? "";
  if (!mime.startsWith("audio/")) return fail("bad_audio", 415);
  const audio = await request.arrayBuffer();
  if (audio.byteLength === 0) return fail("bad_audio", 400);
  if (audio.byteLength > MAX_BYTES) return fail("too_big", 413);

  const form = new FormData();
  form.append("file", new Blob([audio], { type: mime }), mime.includes("ogg") ? "chunk.ogg" : "chunk.wav");
  form.append("model", process.env.GROQ_TRANSCRIBE_MODEL || "whisper-large-v3");
  form.append("response_format", "verbose_json");
  form.append("timestamp_granularities[]", "word");
  form.append("timestamp_granularities[]", "segment");
  form.append("temperature", "0");
  form.append("prompt", PROMPT);

  let res: Response;
  try {
    res = await fetch(`${process.env.GROQ_BASE_URL || "https://api.groq.com/openai/v1"}/audio/transcriptions`, {
      method: "POST",
      headers: { authorization: `Bearer ${key}` },
      body: form,
      signal: AbortSignal.timeout(55_000),
    });
  } catch {
    return fail("upstream", 502);
  }
  if (res.status === 429) {
    return fail("quota", 429, { retryAfter: Number(res.headers.get("retry-after")) || 60 });
  }
  if (res.status === 401 || res.status === 403) return fail("bad_key", 503);
  if (!res.ok) {
    console.error("Groq error", res.status, (await res.text()).slice(0, 500));
    return fail("upstream", 502);
  }
  return NextResponse.json({ words: parseGroq(await res.json()) });
}
