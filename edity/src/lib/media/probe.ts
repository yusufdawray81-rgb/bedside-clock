"use client";
import { ALL_FORMATS, BlobSource, CanvasSink, Input } from "mediabunny";

export type ClipInfo = { durationSec: number; width: number; height: number; thumbnail?: string };

/** Reads length, size (after rotation) and a small thumbnail without loading the whole file. */
export async function probeClip(file: Blob): Promise<ClipInfo> {
  const input = new Input({ source: new BlobSource(file), formats: ALL_FORMATS });
  try {
    const track = await input.getPrimaryVideoTrack();
    if (!track) throw new Error("No video in this file");
    const durationSec = (await input.getDurationFromMetadata()) ?? (await input.computeDuration());
    const width = await track.getDisplayWidth();
    const height = await track.getDisplayHeight();
    let thumbnail: string | undefined;
    try {
      if (await track.canDecode()) {
        const sink = new CanvasSink(track, { width: 160 });
        const at = (await track.getFirstTimestamp()) + Math.min(1, durationSec / 2);
        const frame = await sink.getCanvas(at);
        if (frame) thumbnail = (frame.canvas as HTMLCanvasElement).toDataURL("image/jpeg", 0.7);
      }
    } catch {
      // A missing thumbnail never blocks an import.
    }
    return { durationSec, width, height, thumbnail };
  } finally {
    input.dispose();
  }
}
