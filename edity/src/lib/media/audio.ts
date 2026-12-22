"use client";

export type AudioChunk = {
  index: number;
  start: number; // seconds from the start of the clip
  duration: number;
  silent: boolean;
  hash: string;
  data: ArrayBuffer;
  mime: string;
};

export type AudioMessage =
  | ({ type: "chunk" } & AudioChunk)
  | { type: "progress"; value: number }
  | { type: "done"; chunks: number }
  | { type: "error"; message: string };

/** Extracts a clip's sound in a worker as 16 kHz mono chunks, each well under 4 MB. */
export function extractAudio(
  file: Blob, onProgress: (v: number) => void, signal?: AbortSignal,
): Promise<AudioChunk[]> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(new DOMException("Stopped", "AbortError"));
    const worker = new Worker(new URL("./audio.worker.ts", import.meta.url), { type: "module" });
    const chunks: AudioChunk[] = [];
    const finish = (then: () => void) => {
      worker.terminate();
      signal?.removeEventListener("abort", onAbort);
      then();
    };
    const onAbort = () => finish(() => reject(new DOMException("Stopped", "AbortError")));
    signal?.addEventListener("abort", onAbort);
    worker.onerror = (e) => finish(() => reject(new Error(e.message || "Audio worker crashed")));
    worker.onmessage = (e: MessageEvent<AudioMessage>) => {
      const m = e.data;
      if (m.type === "chunk") chunks.push(m);
      else if (m.type === "progress") onProgress(m.value);
      else if (m.type === "error") finish(() => reject(new Error(m.message)));
      else finish(() => resolve(chunks));
    };
    worker.postMessage(file);
  });
}
