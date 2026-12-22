// Pure transcript maths, shared by the server route and the app.
import type { Clip, Word } from "./types";

export type RawWord = { text: string; start: number; end: number; confidence?: number };

type GroqSegment = { start: number; end: number; avg_logprob?: number; no_speech_prob?: number };
type GroqResponse = { words?: { word: string; start: number; end: number }[]; segments?: GroqSegment[] };

/** Groq's reply → words with confidence. Drops words "heard" where Whisper itself says there was no speech. */
export function parseGroq(res: GroqResponse): RawWord[] {
  const segments = res.segments ?? [];
  const out: RawWord[] = [];
  for (const w of res.words ?? []) {
    const text = w.word.trim();
    if (!text) continue;
    const mid = (w.start + w.end) / 2;
    const seg = segments.find((s) => mid >= s.start && mid <= s.end);
    if (seg && (seg.no_speech_prob ?? 0) > 0.8 && (seg.avg_logprob ?? 0) < -1) continue;
    out.push({
      text, start: w.start, end: w.end,
      ...(seg?.avg_logprob !== undefined ? { confidence: Math.exp(seg.avg_logprob) } : {}),
    });
  }
  return out;
}

/** Joins chunk results into clip time. Every word gets start < end, in order, inside the clip. */
export function stitchChunks(chunks: { start: number; duration: number; words: RawWord[] }[]): RawWord[] {
  const out: RawWord[] = [];
  let prev = 0;
  for (const c of [...chunks].sort((a, b) => a.start - b.start)) {
    const limit = c.start + c.duration;
    for (const w of c.words) {
      const start = Math.min(Math.max(c.start + w.start, prev), Math.max(prev, limit - 0.02));
      const end = Math.max(start + 0.02, Math.min(c.start + w.end, limit));
      out.push({ ...w, start, end });
      prev = start;
    }
  }
  return out;
}

/** Where each clip begins on the project timeline (clips play back to back). */
export function clipOffsets(clips: Pick<Clip, "id" | "durationSec">[]): Map<string, number> {
  const map = new Map<string, number>();
  let t = 0;
  for (const c of clips) {
    map.set(c.id, t);
    t += c.durationSec;
  }
  return map;
}

export function toProjectTime(clipId: string, offset: number, words: RawWord[]): Word[] {
  return words.map((w) => ({ clipId, ...w, start: w.start + offset, end: w.end + offset }));
}

/** Splits words into readable lines: at sentence ends, long pauses, or 14 words. */
export function toLines(words: Word[]): Word[][] {
  const lines: Word[][] = [];
  let line: Word[] = [];
  words.forEach((w, i) => {
    line.push(w);
    const next = words[i + 1];
    if (!next || /[.?!]$/.test(w.text) || next.start - w.end > 0.8 || line.length >= 14) {
      lines.push(line);
      line = [];
    }
  });
  return lines;
}

export function formatTime(sec: number, decimals = 0): string {
  const f = 10 ** decimals;
  const t = Math.floor(sec * f + 1e-6) / f;
  const m = Math.floor(t / 60);
  const s = (t - m * 60).toFixed(decimals);
  return `${m}:${s.padStart(decimals ? 3 + decimals : 2, "0")}`;
}
