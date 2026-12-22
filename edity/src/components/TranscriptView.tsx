"use client";
import { useEffect, useMemo, useRef, useState } from "react";
import { readFromOpfs } from "@/lib/media/opfs";
import { clipOffsets, formatTime, toLines } from "@/lib/transcript";
import type { Project, Word } from "@/lib/types";

/** The clip on top, its words below. Tap a word to hear it; the spoken word lights up. */
export function TranscriptView({ project }: { project: Project }) {
  const [clipIndex, setClipIndex] = useState(0);
  const [loaded, setLoaded] = useState<{ clipId: string; url: string } | null>(null);
  const [missing, setMissing] = useState(false);
  const [tapped, setTapped] = useState<Word | null>(null);
  const video = useRef<HTMLVideoElement>(null);
  const list = useRef<HTMLDivElement>(null);

  const clip = project.clips[clipIndex];
  const offset = useMemo(() => clipOffsets(project.clips).get(clip.id)!, [project, clip]);
  const words = useMemo(() => project.transcript.filter((w) => w.clipId === clip.id), [project, clip]);
  const lines = useMemo(() => {
    let i = 0;
    return toLines(words).map((line) => line.map((w) => ({ w, i: i++ })));
  }, [words]);

  useEffect(() => {
    const player = video.current;
    let url = "";
    let gone = false;
    readFromOpfs(clip.opfsPath).then(
      (file) => {
        if (gone) return;
        url = URL.createObjectURL(file);
        setMissing(false);
        setLoaded({ clipId: clip.id, url });
      },
      () => !gone && setMissing(true),
    );
    return () => {
      gone = true;
      player?.pause(); // the page can stay alive in the background
      if (url) URL.revokeObjectURL(url);
    };
  }, [clip]);

  // Highlight straight in the DOM: re-rendering thousands of words per frame would lag a phone.
  useEffect(() => {
    let raf = 0;
    let lit: Element | null = null;
    const tick = () => {
      const t = (video.current?.currentTime ?? 0) + offset;
      const at = words.findIndex((w) => t >= w.start && t < w.end);
      const el = at < 0 ? null : (list.current?.querySelector(`[data-i="${at}"]`) ?? null);
      if (el !== lit) {
        lit?.classList.remove("word-on");
        el?.classList.add("word-on");
        lit = el;
      }
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [words, offset]);

  function jump(w: Word) {
    setTapped(w);
    const v = video.current;
    if (!v) return;
    v.currentTime = w.start - offset;
    void v.play().catch(() => {});
  }

  return (
    <>
      {project.clips.length > 1 && (
        <div className="-mx-5 mb-3 flex shrink-0 gap-2 overflow-x-auto px-5 pb-2">
          {project.clips.map((c, i) => (
            <button
              key={c.id} aria-pressed={i === clipIndex}
              onClick={() => { setClipIndex(i); setTapped(null); }}
              className={`btn-soft !min-h-11 shrink-0 !px-4 text-sm ${i === clipIndex ? "!bg-sun" : ""}`}
            >
              Clip {i + 1}
            </button>
          ))}
        </div>
      )}

      <div className="sticky top-0 z-10 -mx-5 bg-cream px-5 pb-3">
        {missing ? (
          <p className="card p-5 text-center font-bold">This clip&apos;s video is gone from the phone.</p>
        ) : (
          <video
            ref={video} src={loaded?.clipId === clip.id ? loaded.url : undefined}
            controls playsInline preload="auto" className="h-[34dvh] w-full rounded-2xl bg-ink"
          />
        )}
        <p className="mt-2 text-center text-sm font-bold tabular-nums" aria-live="polite">
          {tapped
            ? `“${tapped.text}” ${formatTime(tapped.start - offset, 2)} → ${formatTime(tapped.end - offset, 2)}`
            : `${words.length} words · ${formatTime(clip.durationSec)}`}
        </p>
      </div>

      <div ref={list} className="flex flex-1 flex-col gap-4 pt-2">
        {lines.map((line) => (
          <div key={line[0].i} className="flex gap-3">
            <span className="w-10 shrink-0 pt-1.5 text-sm font-bold tabular-nums opacity-50">
              {formatTime(line[0].w.start - offset)}
            </span>
            <p className="text-lg font-bold">
              {line.map(({ w, i }) => (
                <button key={i} data-i={i} onClick={() => jump(w)} className="rounded-lg px-1 py-1">{w.text}</button>
              ))}
            </p>
          </div>
        ))}
        {!words.length && <p className="card p-5 text-center opacity-70">No speech in this clip.</p>}
      </div>
    </>
  );
}
