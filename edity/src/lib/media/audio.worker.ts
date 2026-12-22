/// <reference lib="webworker" />
// Pulls the sound out of a clip, off the main thread, as small chunks ready to send.
import {
  ALL_FORMATS, AudioSample, AudioSampleSink, AudioSampleSource, BlobSource, BufferTarget,
  Input, OggOutputFormat, Output, Quality, canEncodeAudio,
} from "mediabunny";
import { MonoResampler, RATE, encodeWav, isSilent, quietestCut } from "./pcm";
import type { AudioMessage } from "./audio";

const OPUS = new Quality({ bitrate: 32_000 });
// Vercel accepts 4.5 MB per request. Opus: 4 min ≈ 1 MB. WAV fallback: 100 s ≈ 3.2 MB.
const OPUS_SEC = 240;
const WAV_SEC = 100;

const post = (m: AudioMessage, transfer: Transferable[] = []) =>
  (self as unknown as DedicatedWorkerGlobalScope).postMessage(m, transfer);

async function encodeOpus(pcm: Float32Array): Promise<ArrayBuffer> {
  const output = new Output({ format: new OggOutputFormat(), target: new BufferTarget() });
  const source = new AudioSampleSource({ codec: "opus", quality: OPUS });
  output.addAudioTrack(source);
  await output.start();
  for (let i = 0; i < pcm.length; i += RATE) {
    const sample = new AudioSample({
      data: pcm.slice(i, i + RATE), format: "f32", numberOfChannels: 1, sampleRate: RATE, timestamp: i / RATE,
    });
    await source.add(sample);
    sample.close();
  }
  await output.finalize();
  return output.target.buffer!;
}

async function hash(pcm: Float32Array): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", pcm.slice().buffer);
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

function toMono(sample: AudioSample): Float32Array {
  const { numberOfChannels: ch, numberOfFrames: frames } = sample;
  const mono = new Float32Array(frames);
  const plane = new Float32Array(frames);
  for (let c = 0; c < ch; c++) {
    sample.copyTo(plane, { planeIndex: c, format: "f32-planar" });
    for (let i = 0; i < frames; i++) mono[i] += plane[i] / ch;
  }
  return mono;
}

async function run(file: Blob) {
  const input = new Input({ source: new BlobSource(file), formats: ALL_FORMATS });
  try {
    const track = await input.getPrimaryAudioTrack();
    if (!track) return post({ type: "done", chunks: 0 });
    if (!(await track.canDecode())) throw new Error("This phone can't read the sound in this clip.");
    const total = (await input.getDurationFromMetadata()) ?? (await input.computeDuration());

    const opus = await canEncodeAudio("opus", { numberOfChannels: 1, sampleRate: RATE, quality: OPUS });
    const maxSamples = (opus ? OPUS_SEC : WAV_SEC) * RATE;
    const buffer = new Float32Array(maxSamples + RATE * 5);
    let filled = 0;
    let start = 0; // samples since clip start
    let chunks = 0;

    const flush = async (count: number) => {
      const pcm = buffer.slice(0, count);
      const silent = isSilent(pcm);
      const data = silent ? new ArrayBuffer(0) : opus ? await encodeOpus(pcm) : encodeWav(pcm);
      post(
        {
          type: "chunk", index: chunks++, start: start / RATE, duration: count / RATE, silent,
          hash: silent ? "" : await hash(pcm), data, mime: opus ? "audio/ogg" : "audio/wav",
        },
        [data],
      );
      buffer.copyWithin(0, count, filled);
      filled -= count;
      start += count;
    };

    const resampler = new MonoResampler();
    for await (const sample of new AudioSampleSink(track).samples()) {
      let out = resampler.push(toMono(sample), sample.sampleRate, sample.timestamp);
      const at = sample.timestamp;
      sample.close();
      while (out.length) {
        const n = Math.min(out.length, buffer.length - filled);
        buffer.set(out.subarray(0, n), filled);
        filled += n;
        out = out.subarray(n);
        if (filled > maxSamples) await flush(quietestCut(buffer.subarray(0, filled), maxSamples));
      }
      post({ type: "progress", value: total ? Math.min(1, at / total) : 0 });
    }
    if (filled > 0) await flush(filled);
    post({ type: "done", chunks });
  } finally {
    input.dispose();
  }
}

self.onmessage = (e: MessageEvent<Blob>) => {
  run(e.data).catch((err) => post({ type: "error", message: err instanceof Error ? err.message : String(err) }));
};
