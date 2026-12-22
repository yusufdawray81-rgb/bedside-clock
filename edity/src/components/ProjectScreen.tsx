"use client";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { EdiSays } from "./EdiSays";
import { TranscriptView } from "./TranscriptView";
import { deleteProject, getProject } from "@/lib/db";
import { ediSays, type LineKey } from "@/lib/edi-lines";
import { useSettings } from "@/lib/settings";
import { TranscribeError, transcribeProject, type TranscribeCode, type TranscribeProgress } from "@/lib/transcribe";
import type { Project } from "@/lib/types";
import { keepAwake } from "@/lib/wake-lock";

const ERROR_LINE: Record<TranscribeCode, LineKey> = {
  quota: "outOfBreath", no_key: "noKey", bad_key: "badKey", no_passcode: "noPasscode",
  locked: "locked", offline: "offline", upstream: "hiccup", audio: "hiccup",
};
const STAGE_LINE = { audio: "gettingSound", listening: "listening", pacing: "pacing" } as const;

export function ProjectScreen() {
  const id = useSearchParams().get("id") ?? "";
  return <OneProject key={id} id={id} />; // the key stops one project's state leaking into another
}

function OneProject({ id }: { id: string }) {
  const router = useRouter();
  const quiet = useSettings((s) => s.quietMode);
  const [project, setProject] = useState<Project | null | undefined>(undefined);
  const [progress, setProgress] = useState<TranscribeProgress | null>(null);
  const [error, setError] = useState<TranscribeError | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const stop = new AbortController();
    (async () => {
      const found = await getProject(id);
      if (stop.signal.aborted) return;
      setProject(found ?? null);
      setError(null);
      if (found?.status !== "transcribing") return;
      const release = keepAwake();
      try {
        const done = await transcribeProject(found, (p) => !stop.signal.aborted && setProgress(p), stop.signal);
        if (!stop.signal.aborted) setProject(done);
      } catch (e) {
        if (stop.signal.aborted) return;
        console.error(e);
        setError(e instanceof TranscribeError ? e : new TranscribeError("upstream"));
      } finally {
        release();
      }
    })().catch((e) => {
      console.error(e);
      if (!stop.signal.aborted) setProject(null);
    });
    return () => stop.abort();
  }, [id, attempt]);

  async function remove() {
    if (!confirm("Delete this project and its clips from this phone?")) return;
    await deleteProject(id);
    router.replace("/");
  }

  if (project === undefined) return null;
  if (project === null) {
    return (
      <div className="flex flex-1 flex-col justify-center gap-8">
        <EdiSays text="That project isn't on this phone." state="oops" size={150} />
        <Link href="/" className="btn-main">Back home</Link>
      </div>
    );
  }

  const header = (
    <header className="flex items-center gap-3">
      <Link href="/" className="btn-soft !min-h-11 shrink-0 !px-4 text-sm">← Home</Link>
      <h1 className="truncate text-xl font-black">{project.name}</h1>
    </header>
  );

  if (project.status === "transcribing") {
    const value = progress?.value ?? 0;
    return (
      <>
        {header}
        <div className="flex flex-1 flex-col justify-center gap-6">
          {error ? (
            <>
              <EdiSays text={ediSays(ERROR_LINE[error.code], quiet)} state="oops" size={160} />
              {error.code === "audio" && <p className="text-center opacity-70">{error.message}</p>}
              {error.code === "quota" && error.retryAfter && (
                <p className="text-center opacity-70">
                  Try again in about {error.retryAfter < 90 ? `${Math.ceil(error.retryAfter)} seconds` : `${Math.ceil(error.retryAfter / 60)} minutes`}.
                  Finished parts are saved.
                </p>
              )}
              <button className="btn-main" onClick={() => { setError(null); setAttempt((n) => n + 1); }}>Try again</button>
            </>
          ) : (
            <>
              <EdiSays text={ediSays(STAGE_LINE[progress?.stage ?? "audio"], quiet)} state="working" progress={value} size={170} />
              <p className="text-center text-xl font-black">{Math.round(value * 100)}%</p>
              {project.clips.length > 1 && (
                <p className="text-center opacity-60">Clip {progress?.clip ?? 1} of {project.clips.length}</p>
              )}
            </>
          )}
        </div>
        <button onClick={remove} className="mt-6 min-h-12 font-bold opacity-60">Delete project</button>
      </>
    );
  }

  return (
    <>
      {header}
      <div className="my-5">
        <EdiSays text={ediSays(project.transcript.length ? "heard" : "noSpeech", quiet)} state={project.transcript.length ? "happy" : "asking"} size={84} />
      </div>
      <TranscriptView project={project} />
      <button onClick={remove} className="mt-6 min-h-12 font-bold opacity-60">Delete project</button>
    </>
  );
}
