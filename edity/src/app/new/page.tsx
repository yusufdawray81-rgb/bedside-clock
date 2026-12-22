"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { EdiSays } from "@/components/EdiSays";
import { saveProject } from "@/lib/db";
import { ediSays } from "@/lib/edi-lines";
import { removeFromOpfs, saveToOpfs } from "@/lib/media/opfs";
import { probeClip, type ClipInfo } from "@/lib/media/probe";
import { useSettings } from "@/lib/settings";
import { STYLE_CHOICES } from "@/lib/styles";
import { formatTime } from "@/lib/transcript";
import { emptyPlan, type Clip, type Format } from "@/lib/types";

type Picked = { id: string; file: File; info: ClipInfo };
type Step = "clips" | "format" | "style" | "copying";

const FORMATS: { id: Format; name: string; blurb: string; box: string }[] = [
  { id: "short_9x16", name: "Short", blurb: "Tall 9:16 for TikTok, Reels and Shorts", box: "h-14 w-8" },
  { id: "youtube_16x9", name: "YouTube", blurb: "Wide 16:9 for long videos", box: "h-8 w-14" },
];

export default function NewVideo() {
  const router = useRouter();
  const quiet = useSettings((s) => s.quietMode);
  const picker = useRef<HTMLInputElement>(null);
  const [step, setStep] = useState<Step>("clips");
  const [clips, setClips] = useState<Picked[]>([]);
  const [reading, setReading] = useState(false);
  const [format, setFormat] = useState<Format>("short_9x16");
  const [style, setStyle] = useState<string>(STYLE_CHOICES[0].id);
  const [progress, setProgress] = useState(0);
  const [error, setError] = useState("");

  // Next keeps visited pages alive in the background, so start fresh for the next video.
  useEffect(() => () => {
    setStep("clips");
    setClips([]);
    setProgress(0);
    setError("");
  }, []);

  async function addFiles(list: FileList | null) {
    if (!list?.length) return;
    const files = [...list];
    setReading(true);
    setError("");
    const bad: string[] = [];
    // One at a time: phones run out of video decoders if ten clips open at once.
    for (const file of files) {
      try {
        const info = await probeClip(file);
        setClips((c) => [...c, { id: crypto.randomUUID(), file, info }]);
      } catch {
        bad.push(file.name);
      }
    }
    if (bad.length) setError(`Couldn't read: ${bad.join(", ")}`);
    setReading(false);
  }

  function toFormat() {
    setFormat(clips[0].info.width > clips[0].info.height ? "youtube_16x9" : "short_9x16");
    setStep("format");
  }

  function moveUp(i: number) {
    setClips((c) => {
      const next = [...c];
      [next[i - 1], next[i]] = [next[i], next[i - 1]];
      return next;
    });
  }

  async function create() {
    setStep("copying");
    setProgress(0);
    setError("");
    const id = crypto.randomUUID();
    const total = clips.reduce((n, c) => n + c.file.size, 0);
    try {
      const { quota = Infinity, usage = 0 } = await navigator.storage.estimate();
      if (total > quota - usage) throw new DOMException("full", "QuotaExceededError");
      await navigator.storage.persist?.(); // ask Android not to clear our files
      let done = 0;
      let shown = 0;
      const saved: Clip[] = [];
      for (const c of clips) {
        const ext = /\.\w{2,4}$/.exec(c.file.name)?.[0] ?? ".mp4";
        const opfsPath = `projects/${id}/${c.id}${ext}`;
        await saveToOpfs(opfsPath, c.file, (n) => {
          done += n;
          if (done / total - shown > 0.01) setProgress((shown = done / total));
        });
        const { durationSec, width, height } = c.info;
        saved.push({ id: c.id, opfsPath, durationSec, width, height, name: c.file.name });
      }
      const now = Date.now();
      await saveProject({
        id,
        name: new Date(now).toLocaleString("en-ZA", { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }),
        createdAt: now, updatedAt: now, status: "transcribing", format, clips: saved,
        transcript: [], styleCardId: style, plan: emptyPlan(), history: [],
        thumbnail: clips.find((c) => c.info.thumbnail)?.info.thumbnail,
      });
      router.replace(`/project?id=${id}`);
    } catch (e) {
      await removeFromOpfs(`projects/${id}`).catch(() => {});
      setError(
        e instanceof DOMException && e.name === "QuotaExceededError"
          ? "Not enough space on this phone. Delete an old project or free some storage."
          : "Couldn't copy the clips. Try picking them again.",
      );
      setStep("clips");
    }
  }

  const totalSec = clips.reduce((n, c) => n + c.info.durationSec, 0);

  if (step === "copying") {
    return (
      <div className="flex flex-1 flex-col justify-center">
        <EdiSays text={ediSays("copying", quiet)} state="working" progress={progress} size={170} />
        <p className="mt-6 text-center text-xl font-black">{Math.round(progress * 100)}%</p>
      </div>
    );
  }

  return (
    <>
      <header className="flex items-center gap-3">
        {step === "clips" ? (
          <Link href="/" className="btn-soft !min-h-11 !px-4 text-sm">← Home</Link>
        ) : (
          <button onClick={() => setStep(step === "style" ? "format" : "clips")} className="btn-soft !min-h-11 !px-4 text-sm">
            ← Back
          </button>
        )}
        <h1 className="text-2xl font-black">New video</h1>
      </header>

      <div className="my-6">
        <EdiSays
          text={ediSays(step === "clips" ? "pickClips" : step === "format" ? "pickFormat" : "pickStyle", quiet)}
          state={reading ? "thinking" : "idle"} size={96}
        />
      </div>

      {error && <p role="alert" className="mb-4 rounded-2xl bg-orange/15 p-4 font-bold">{error}</p>}

      <div className="flex-1 pb-6">
        {step === "clips" && (
          <>
            <input
              ref={picker} type="file" accept="video/*" multiple hidden aria-label="Video clips"
              onChange={(e) => { void addFiles(e.target.files); e.target.value = ""; }}
            />
            {clips.length > 0 && (
              <>
                <p className="mb-3 text-sm font-extrabold opacity-60">
                  {clips.length} {clips.length === 1 ? "clip" : "clips"} · {formatTime(totalSec)}
                </p>
                <ul className="flex flex-col gap-3">
                  {clips.map((c, i) => (
                    <li key={c.id} className="card flex items-center gap-3 p-3">
                      <div
                        className="h-14 w-14 shrink-0 rounded-xl bg-sun/40 bg-cover bg-center"
                        style={c.info.thumbnail ? { backgroundImage: `url(${c.info.thumbnail})` } : undefined}
                      />
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-extrabold">{c.file.name}</p>
                        <p className="text-sm opacity-60">{formatTime(c.info.durationSec)}</p>
                      </div>
                      {i > 0 && (
                        <button onClick={() => moveUp(i)} className="h-12 w-10 text-xl font-black" aria-label={`Move clip ${i + 1} up`}>↑</button>
                      )}
                      <button
                        onClick={() => setClips((all) => all.filter((x) => x.id !== c.id))}
                        className="h-12 w-10 text-xl font-black" aria-label={`Remove clip ${i + 1}`}
                      >×</button>
                    </li>
                  ))}
                </ul>
                <button onClick={() => picker.current?.click()} disabled={reading} className="btn-soft mt-4 w-full">＋ Add more</button>
              </>
            )}
          </>
        )}

        {step === "format" && (
          <div className="flex flex-col gap-3">
            {FORMATS.map((f) => (
              <Choice key={f.id} on={format === f.id} onPick={() => setFormat(f.id)} name={f.name} blurb={f.blurb}>
                <span className="grid h-14 w-14 place-items-center"><span className={`${f.box} rounded-md bg-sun`} /></span>
              </Choice>
            ))}
          </div>
        )}

        {step === "style" && (
          <div className="flex flex-col gap-3">
            {STYLE_CHOICES.map((s) => (
              <Choice key={s.id} on={style === s.id} onPick={() => setStyle(s.id)} name={s.name} blurb={s.blurb} />
            ))}
          </div>
        )}
      </div>

      <div className="sticky bottom-4">
        {step === "clips" ? (
          clips.length ? (
            <button className="btn-main" onClick={toFormat} disabled={reading}>{reading ? "Reading clips…" : "Next"}</button>
          ) : (
            <button className="btn-main" onClick={() => picker.current?.click()} disabled={reading}>
              {reading ? "Reading clips…" : "Pick clips"}
            </button>
          )
        ) : step === "format" ? (
          <button className="btn-main" onClick={() => setStep("style")}>Next</button>
        ) : (
          <button className="btn-main" onClick={create}>Go, Edi!</button>
        )}
      </div>
    </>
  );
}

function Choice({ on, onPick, name, blurb, children }: {
  on: boolean; onPick: () => void; name: string; blurb: string; children?: React.ReactNode;
}) {
  return (
    <button onClick={onPick} aria-pressed={on} className="card flex items-center gap-4 p-4 text-left">
      {children}
      <span>
        <span className="block text-lg font-extrabold">{name}</span>
        <span className="text-sm opacity-70">{blurb}</span>
      </span>
    </button>
  );
}
