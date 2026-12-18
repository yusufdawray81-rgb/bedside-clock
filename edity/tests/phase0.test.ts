import { describe, expect, it } from "vitest";
import { LINES, ediSays } from "@/lib/edi-lines";
import { emptyPlan } from "@/lib/types";

describe("Edi lines", () => {
  it("quiet mode gives plain text, never a joke", () => {
    for (const key of Object.keys(LINES) as (keyof typeof LINES)[]) {
      expect(ediSays(key, true)).toBe(LINES[key].quiet);
      expect(LINES[key].cheeky).toContain(ediSays(key, false, 7));
    }
  });
});

describe("EditPlan", () => {
  it("empty plan targets -14 LUFS", () => {
    expect(emptyPlan().audio.targetLufs).toBe(-14);
  });
});
