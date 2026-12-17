"use client";
import { useState } from "react";
import { EdiSays } from "@/components/EdiSays";
import { ediSays } from "@/lib/edi-lines";
import { useSettings } from "@/lib/settings";

export default function Unlock() {
  const quiet = useSettings((s) => s.quietMode);
  const [passcode, setPasscode] = useState("");
  const [wrong, setWrong] = useState(false);
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    const res = await fetch("/api/unlock", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ passcode }),
    }).catch(() => null);
    setBusy(false);
    if (res?.ok) window.location.replace("/");
    else setWrong(true);
  }

  return (
    <form onSubmit={submit} className="flex flex-1 flex-col justify-center gap-8">
      <EdiSays
        key={String(wrong)}
        text={ediSays(wrong ? "wrongPass" : "locked", quiet)}
        state={wrong ? "oops" : "asking"}
        size={150}
      />
      <input
        type="password"
        inputMode="text"
        autoComplete="current-password"
        autoFocus
        value={passcode}
        onChange={(e) => { setPasscode(e.target.value); setWrong(false); }}
        placeholder="Passcode"
        aria-label="Passcode"
        className="card h-16 w-full px-6 text-center text-xl font-bold outline-none focus:ring-4 focus:ring-sun"
      />
      <button className="btn-main" disabled={!passcode || busy}>{busy ? "Checking…" : "Let me in"}</button>
    </form>
  );
}
