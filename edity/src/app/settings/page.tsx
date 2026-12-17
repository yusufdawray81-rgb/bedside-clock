"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { Edi } from "@/components/Edi";
import { clearAllStorage } from "@/lib/db";
import { ediSays } from "@/lib/edi-lines";
import { useSettings } from "@/lib/settings";

type Health = { provider: string; keys: Record<string, boolean>; passcode: boolean };

export default function Settings() {
  const { quietMode, setQuietMode } = useSettings();
  const [health, setHealth] = useState<Health | null>(null);
  const [usage, setUsage] = useState<string>("");
  const [msg, setMsg] = useState("");

  useEffect(() => {
    fetch("/api/health").then((r) => r.json()).then(setHealth).catch(() => {});
    navigator.storage?.estimate?.().then((e) => {
      setUsage(`${((e.usage ?? 0) / 1e6).toFixed(1)} MB used`);
    });
  }, [msg]);

  async function clearAll() {
    if (!confirm("Delete every project and video file on this phone?")) return;
    await clearAllStorage();
    setMsg(ediSays("cleared", quietMode));
  }

  async function lock() {
    await fetch("/api/unlock", { method: "DELETE" });
    window.location.replace("/unlock");
  }

  return (
    <>
      <header className="flex items-center gap-3">
        <Link href="/" className="btn-soft !min-h-11 !px-4 text-sm">← Back</Link>
        <h1 className="text-2xl font-black">Settings</h1>
        <div className="ml-auto"><Edi size={48} /></div>
      </header>

      <div className="mt-6 flex flex-col gap-4">
        <label className="card flex items-center justify-between gap-4 p-5">
          <span>
            <span className="block text-lg font-extrabold">Quiet mode</span>
            <span className="text-sm opacity-60">Edi skips the jokes and just says what&apos;s happening.</span>
          </span>
          <input
            type="checkbox" checked={quietMode} onChange={(e) => setQuietMode(e.target.checked)}
            className="h-7 w-7 shrink-0 accent-orange"
          />
        </label>

        <div className="card p-5">
          <p className="text-lg font-extrabold">AI provider</p>
          <p className="opacity-70">{health ? health.provider : "…"}</p>
          {health && (
            <ul className="mt-3 grid grid-cols-2 gap-1 text-sm">
              {Object.entries(health.keys).map(([k, ok]) => (
                <li key={k}>{ok ? "✅" : "⚪️"} {k}</li>
              ))}
              <li>{health.passcode ? "🔒" : "⚠️"} passcode</li>
            </ul>
          )}
        </div>

        <div className="card flex flex-col gap-3 p-5">
          <p className="text-lg font-extrabold">Storage on this phone</p>
          <p className="opacity-70">{usage || "…"}</p>
          <button onClick={clearAll} className="btn-soft text-red-700">Clear all storage</button>
          {msg && <p className="text-center font-bold">{msg}</p>}
        </div>

        {health?.passcode && (
          <button onClick={lock} className="btn-soft">🔒 Lock (forget passcode on this phone)</button>
        )}
      </div>
    </>
  );
}
