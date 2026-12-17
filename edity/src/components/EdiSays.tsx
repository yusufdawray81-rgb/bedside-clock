"use client";
import { Edi, type EdiState } from "./Edi";

/** Edi with a speech bubble. */
export function EdiSays({
  text, state = "idle", wave, size = 120, progress,
}: { text: string; state?: EdiState; wave?: boolean; size?: number; progress?: number }) {
  return (
    <div className="flex flex-col items-center gap-3">
      <Edi state={state} wave={wave} size={size} progress={progress} />
      <p
        className="bubble max-w-xs rounded-3xl bg-white px-5 py-3 text-center text-lg font-bold shadow-[0_4px_0_#2B1D0E1A]"
        aria-live="polite"
      >
        {text}
      </p>
    </div>
  );
}
