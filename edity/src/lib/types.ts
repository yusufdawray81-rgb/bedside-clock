// Core data model (spec §3). The AI never touches pixels: it only edits EditPlans.

export type Format = "short_9x16" | "youtube_16x9";
export type ProjectStatus = "new" | "transcribing" | "editing" | "exported";

export type Project = {
  id: string;
  name: string;
  createdAt: number;
  updatedAt: number;
  status: ProjectStatus;
  format: Format;
  clips: Clip[];
  transcript: Word[];
  styleCardId: string;
  plan: EditPlan;
  history: EditPlan[];
  thumbnail?: string; // small JPEG data URL
};

export type Clip = { id: string; opfsPath: string; durationSec: number; width: number; height: number; name?: string };
export type Word = { clipId: string; text: string; start: number; end: number; confidence?: number };

export type EditPlan = {
  version: number;
  segments: Segment[];
  captions: CaptionLine[];
  hook?: { text: string; start: number; end: number };
  zooms: Zoom[];
  overlays: Overlay[];
  chapters?: { title: string; start: number }[];
  audio: { targetLufs: -14; denoise: boolean };
  decisions: Decision[];
};

export type Segment = { id: string; clipId: string; in: number; out: number };
export type CaptionLine = { id: string; words: { text: string; start: number; end: number }[] };
export type Zoom = { id: string; start: number; end: number; scale: number; anchor: "face" | "center" };
export type Overlay = {
  id: string;
  kind: "photo" | "video";
  src: string;
  credit: string;
  start: number;
  end: number;
  layout: "cluster" | "full" | "pip";
};
export type Decision = {
  id: string;
  targetId: string;
  kind: "cut" | "take" | "zoom" | "overlay" | "caption" | "hook" | "chapter";
  reason: string;
};

export type StyleCard = {
  id: string;
  name: string;
  captions: {
    font: string;
    sizePct: number;
    color: string;
    highlightColor: string;
    stroke: boolean;
    wordsPerLine: number;
    animation: "pop" | "karaoke" | "none";
    yPct: number;
  };
  hook: { enabled: boolean; yPct: number; maxWords: number };
  pace: "fast" | "medium" | "calm";
  zooms: { frequency: "every_sentence" | "key_words" | "rare"; scale: number };
  overlays: { frequency: "high" | "medium" | "low"; layout: "cluster" | "full" | "pip" };
  safeZone: { x: [number, number]; y: [number, number] };
  notes: string[];
};

export function emptyPlan(): EditPlan {
  return {
    version: 1,
    segments: [],
    captions: [],
    zooms: [],
    overlays: [],
    audio: { targetLufs: -14, denoise: true },
    decisions: [],
  };
}
