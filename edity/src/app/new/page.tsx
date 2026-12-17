"use client";
import Link from "next/link";
import { EdiSays } from "@/components/EdiSays";
import { ediSays } from "@/lib/edi-lines";
import { useSettings } from "@/lib/settings";

// Phase 1 builds the real import flow here.
export default function NewVideo() {
  const quiet = useSettings((s) => s.quietMode);
  return (
    <div className="flex flex-1 flex-col justify-center gap-10">
      <EdiSays text={ediSays("comingSoon", quiet)} state="thinking" size={150} />
      <Link href="/" className="btn-main">Back home</Link>
    </div>
  );
}
