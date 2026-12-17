import { describe, expect, it } from "vitest";
import { passcodeToken, safeEqual } from "@/lib/passcode";
import { LINES, ediSays } from "@/lib/edi-lines";
import { emptyPlan } from "@/lib/types";

describe("passcode", () => {
  it("is stable and differs per passcode", async () => {
    const a = await passcodeToken("sunny");
    expect(a).toBe(await passcodeToken("sunny"));
    expect(a).not.toBe(await passcodeToken("sunny2"));
    expect(a).toMatch(/^[0-9a-f]{64}$/);
  });
  it("safeEqual", () => {
    expect(safeEqual("abc", "abc")).toBe(true);
    expect(safeEqual("abc", "abd")).toBe(false);
    expect(safeEqual("abc", "ab")).toBe(false);
  });
});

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
