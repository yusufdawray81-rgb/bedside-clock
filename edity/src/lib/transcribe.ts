"use client";
import { cacheGet, cacheSet, saveProject } from "./db";
import { extractAudio } from "./media/audio";
import { readFromOpfs } from "./media/opfs";
import { clipOffsets, stitchChunks, toProjectTime, type RawWord } from "./transcript";
import type { Project, Word } from "./types";

export type TranscribeCode =
  | "quota" | "no_key" | "bad_key" | "no_passcode" | "locked" | "offline" | "upstream" | "audio";

export class TranscribeError extends Error {
  constructor(public code: TranscribeCode, public retryAfter?: number, detail?: string) {
    super(detail ?? code);
  }
}

export type TranscribeProgress = { clip: number; clips: number; stage: "audio" | "listening" | "pacing"; value: number };

// Groq's free tier allows 10 requests a minute. Stay just under it instead of hitting errors.
const PER_MINUTE = 9;
const sent: number[] = [];

async function pace(signal: AbortSignal, onWait: () => void) {
  while (sent.length && Date.now() - sent[0] > 60_000) sent.shift();
  if (sent.length >= PER_MINUTE) {
    onWait();
    const wait = 60_500 - (Date.now() - sent[0]);
    await new Promise<void>((resolve, reject) => {
      const stop = () => { clearTimeout(timer); reject(new DOMException("Stopped", "AbortError")); };
      const timer = setTimeout(() => { signal.removeEventListener("abort", stop); resolve(); }, wait);
      signal.addEventListener("abort", stop, { once: true });
    });
    sent.shift();
  }
  sent.push(Date.now());
}

async function send(data: ArrayBuffer, mime: string, signal: AbortSignal): Promise<RawWord[]> {
  let res: Response;
  try {
    res = await fetch("/api/transcribe", { method: "POST", headers: { "content-type": mime }, body: data, signal });
  } catch (e) {
    if (signal.aborted) throw e;
    throw new TranscribeError("offline");
  }
  const body = (await res.json().catch(() => ({}))) as { words?: RawWord[]; error?: string; retryAfter?: number };
  if (res.ok && body.words) return body.words;
  const known: TranscribeCode[] = ["quota", "no_key", "bad_key", "no_passcode", "locked"];
  const code = known.find((c) => c === body.error) ?? "upstream";
  throw new TranscribeError(code, body.retryAfter);
}

/**
 * Transcribes every clip and saves the result. Each chunk is cached by its sound, so
 * stopping, failing or retrying never pays for the same audio twice.
 */
export async function transcribeProject(
  project: Project, onProgress: (p: TranscribeProgress) => void, signal: AbortSignal,
): Promise<Project> {
  const clips = project.clips.length;
  const offsets = clipOffsets(project.clips);
  const transcript: Word[] = [];

  for (const [i, clip] of project.clips.entries()) {
    const report = (stage: TranscribeProgress["stage"], part: number) =>
      onProgress({ clip: i + 1, clips, stage, value: (i + part) / clips });
    report("audio", 0);

    let chunks;
    try {
      chunks = await extractAudio(await readFromOpfs(clip.opfsPath), (v) => report("audio", v * 0.5), signal);
    } catch (e) {
      if (signal.aborted) throw e;
      throw new TranscribeError("audio", undefined, `Clip ${i + 1}: ${e instanceof Error ? e.message : "unreadable"}`);
    }

    const parts = [];
    for (const [n, chunk] of chunks.entries()) {
      let words: RawWord[] = [];
      if (!chunk.silent) {
        const cacheKey = `stt:v1:${chunk.hash}`;
        const hit = await cacheGet<RawWord[]>(cacheKey);
        const at = 0.5 + (n / chunks.length) * 0.5;
        if (hit) words = hit;
        else {
          await pace(signal, () => report("pacing", at));
          report("listening", at);
          words = await send(chunk.data, chunk.mime, signal);
          await cacheSet(cacheKey, words);
        }
      }
      parts.push({ start: chunk.start, duration: chunk.duration, words });
    }
    transcript.push(...toProjectTime(clip.id, offsets.get(clip.id)!, stitchChunks(parts)));
    report("listening", 1);
  }

  signal.throwIfAborted();
  const done: Project = { ...project, transcript, status: "editing" };
  await saveProject(done);
  return done;
}
