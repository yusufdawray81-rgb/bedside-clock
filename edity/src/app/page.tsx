"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { EdiSays } from "@/components/EdiSays";
import { listProjects } from "@/lib/db";
import { ediSays } from "@/lib/edi-lines";
import { useSettings } from "@/lib/settings";
import type { Project } from "@/lib/types";

const STATUS_LABEL: Record<Project["status"], string> = {
  new: "Just started",
  transcribing: "Listening…",
  editing: "Transcript ready",
  exported: "Exported",
};

export default function Home() {
  const quiet = useSettings((s) => s.quietMode);
  const [projects, setProjects] = useState<Project[] | null>(null);
  const [seed, setSeed] = useState(0);

  useEffect(() => {
    const pick = (list: Project[]) => {
      setSeed(Math.floor(Math.random() * 1000));
      setProjects(list);
    };
    listProjects().then(pick).catch(() => pick([]));
  }, []);

  const line = ediSays(projects?.length ? "homeBack" : "homeEmpty", quiet, seed);

  return (
    <>
      <header className="flex items-center justify-between">
        <h1 className="text-3xl font-black tracking-tight">
          Edit<span className="text-orange">y</span>
        </h1>
        <Link href="/settings" className="btn-soft !min-h-11 !px-4 text-sm" aria-label="Settings">
          ⚙︎ Settings
        </Link>
      </header>

      <section className="mt-6 mb-8">
        {projects !== null && <EdiSays text={line} wave size={150} />}
      </section>

      <Link href="/new" className="btn-main">＋ New video</Link>

      <section className="mt-8 flex-1">
        <h2 className="mb-3 text-sm font-extrabold uppercase tracking-wider opacity-60">Your videos</h2>
        {projects === null ? null : projects.length === 0 ? (
          <p className="card p-5 text-center opacity-70">Nothing here yet.</p>
        ) : (
          <ul className="flex flex-col gap-3">
            {projects.map((p) => (
              <li key={p.id}>
                <Link href={`/project?id=${p.id}`} className="card flex items-center gap-4 p-3">
                <div
                  className={`shrink-0 overflow-hidden rounded-xl bg-sun/40 ${p.format === "short_9x16" ? "h-20 w-12" : "h-12 w-20"}`}
                  style={p.thumbnail ? { backgroundImage: `url(${p.thumbnail})`, backgroundSize: "cover" } : undefined}
                />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-lg font-extrabold">{p.name}</p>
                  <p className="text-sm opacity-60">
                    {p.format === "short_9x16" ? "Short" : "YouTube"} · {STATUS_LABEL[p.status]}
                  </p>
                </div>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
