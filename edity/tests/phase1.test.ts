import { afterEach, describe, expect, it, vi } from "vitest";
import { MonoResampler, RATE, encodeWav, isSilent, quietestCut } from "@/lib/media/pcm";
import { clipOffsets, formatTime, parseGroq, stitchChunks, toLines, toProjectTime } from "@/lib/transcript";
import { POST } from "@/app/api/transcribe/route";

/** Feeds audio in small blocks, like a real decoder does. */
function resample(seconds: number, rate: number, signal: (t: number) => number, startAt = 0) {
  const r = new MonoResampler();
  const out: number[] = [];
  const total = Math.round(seconds * rate);
  for (let i = 0; i < total; i += 1024) {
    const block = Float32Array.from({ length: Math.min(1024, total - i) }, (_, k) => signal((i + k) / rate));
    out.push(...r.push(block, rate, startAt + i / rate));
  }
  return Float32Array.from(out);
}
const firstLoud = (pcm: Float32Array) => pcm.findIndex((v) => Math.abs(v) > 0.3) / RATE;

describe("MonoResampler", () => {
  for (const rate of [48000, 44100, 16000, 8000]) {
    it(`keeps time exactly at ${rate} Hz`, () => {
      const pcm = resample(20, rate, (t) => (t >= 15 ? 0.8 : 0));
      expect(pcm.length / RATE).toBeCloseTo(20, 2);
      expect(firstLoud(pcm)).toBeCloseTo(15, 2);
    });
  }
  it("fills a late start with silence and drops audio before zero", () => {
    expect(firstLoud(resample(2, 48000, () => 0.8, 0.5))).toBeCloseTo(0.5, 2);
    expect(resample(2, 48000, () => 0.8, -0.5).length / RATE).toBeCloseTo(1.5, 2);
  });
});

describe("chunking", () => {
  it("cuts in the quiet part, never past the limit", () => {
    const pcm = new Float32Array(130 * RATE).fill(0.5);
    pcm.fill(0, 90 * RATE, 91 * RATE);
    const cut = quietestCut(pcm, 100 * RATE) / RATE;
    expect(cut).toBeGreaterThan(90);
    expect(cut).toBeLessThan(91);
    expect(quietestCut(new Float32Array(130 * RATE).fill(0.5), 100 * RATE)).toBeLessThanOrEqual(100 * RATE);
  });
  it("a WAV fallback chunk stays under 4 MB", () => {
    const wav = encodeWav(new Float32Array(100 * RATE));
    expect(wav.byteLength).toBeLessThan(4 * 1024 * 1024);
    expect(new TextDecoder().decode(wav.slice(0, 4))).toBe("RIFF");
  });
  it("spots silence", () => {
    const pcm = new Float32Array(RATE);
    expect(isSilent(pcm)).toBe(true);
    pcm.fill(0.1, 5000, 8000);
    expect(isSilent(pcm)).toBe(false);
  });
});

describe("transcript", () => {
  it("offsets words by chunk, then by clip", () => {
    const words = stitchChunks([
      { start: 240, duration: 60, words: [{ text: "later", start: 1, end: 1.5 }] },
      { start: 0, duration: 240, words: [{ text: "first", start: 2, end: 2.5 }] },
    ]);
    expect(words.map((w) => [w.text, w.start, w.end])).toEqual([["first", 2, 2.5], ["later", 241, 241.5]]);
    const offsets = clipOffsets([{ id: "a", durationSec: 10 }, { id: "b", durationSec: 5 }]);
    expect(toProjectTime("b", offsets.get("b")!, words)[0]).toMatchObject({ clipId: "b", start: 12, end: 12.5 });
  });
  it("every word has start < end, in order, even when Whisper's timings are broken", () => {
    const words = stitchChunks([{ start: 10, duration: 5, words: [
      { text: "a", start: 1, end: 1 }, { text: "b", start: 0.5, end: 0.4 }, { text: "c", start: 9, end: 12 },
    ] }]);
    words.forEach((w, i) => {
      expect(w.end).toBeGreaterThan(w.start);
      if (i) expect(w.start).toBeGreaterThanOrEqual(words[i - 1].start);
      expect(w.end).toBeLessThanOrEqual(15.001);
    });
  });
  it("drops words invented over silence and adds confidence", () => {
    const words = parseGroq({
      words: [{ word: " Hi", start: 0, end: 0.4 }, { word: "Thanks", start: 5, end: 5.5 }],
      segments: [
        { start: 0, end: 1, avg_logprob: -0.1, no_speech_prob: 0.01 },
        { start: 4, end: 6, avg_logprob: -1.5, no_speech_prob: 0.95 },
      ],
    });
    expect(words.map((w) => w.text)).toEqual(["Hi"]);
    expect(words[0].confidence).toBeCloseTo(0.905, 2);
  });
  it("breaks lines at sentences and pauses", () => {
    const w = (text: string, start: number) => ({ clipId: "a", text, start, end: start + 0.3 });
    expect(toLines([w("Hi.", 0), w("So", 0.4), w("then", 3)]).map((l) => l.length)).toEqual([1, 1, 1]);
  });
  it("formats time", () => {
    expect(formatTime(65.4)).toBe("1:05");
    expect(formatTime(5.678, 2)).toBe("0:05.67");
    expect(formatTime(119.999, 2)).toBe("1:59.99");
  });
});

describe("/api/transcribe", () => {
  afterEach(() => { vi.unstubAllEnvs(); vi.unstubAllGlobals(); });
  const call = (bytes = 10, type = "audio/ogg") =>
    POST(new Request("http://x/api/transcribe", { method: "POST", headers: { "content-type": type }, body: new Uint8Array(bytes) }));

  it("refuses without a key, without a passcode in production, and oversize or non-audio bodies", async () => {
    vi.stubEnv("GROQ_API_KEY", "");
    expect(await (await call()).json()).toEqual({ error: "no_key" });
    vi.stubEnv("GROQ_API_KEY", "k");
    vi.stubEnv("NODE_ENV", "production");
    vi.stubEnv("APP_PASSCODE", "");
    expect(await (await call()).json()).toEqual({ error: "no_passcode" });
    vi.stubEnv("APP_PASSCODE", "sunny");
    expect((await call(4 * 1024 * 1024 + 1)).status).toBe(413);
    expect((await call(10, "text/plain")).status).toBe(415);
  });
  it("asks Groq for word timings and passes a 429 on once", async () => {
    vi.stubEnv("GROQ_API_KEY", "k");
    const fetchMock = vi.fn(async (_url: string, init: RequestInit) => {
      const form = init.body as FormData;
      expect(form.getAll("timestamp_granularities[]")).toEqual(["word", "segment"]);
      return new Response("{}", { status: 429, headers: { "retry-after": "42" } });
    });
    vi.stubGlobal("fetch", fetchMock);
    const res = await call();
    expect(res.status).toBe(429);
    expect(await res.json()).toEqual({ error: "quota", retryAfter: 42 });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
