import { NextResponse } from "next/server";
import { PASS_COOKIE, passcodeToken, safeEqual } from "@/lib/passcode";

export async function POST(request: Request) {
  const expected = process.env.APP_PASSCODE;
  const body = (await request.json().catch(() => ({}))) as { passcode?: string };
  const given = (body.passcode ?? "").trim();

  if (!expected) return NextResponse.json({ ok: true });
  if (!safeEqual(await passcodeToken(given), await passcodeToken(expected))) {
    return NextResponse.json({ ok: false }, { status: 401 });
  }
  const res = NextResponse.json({ ok: true });
  res.cookies.set(PASS_COOKIE, await passcodeToken(expected), {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 24 * 365,
  });
  return res;
}

/** "Lock" button in Settings: forget the passcode on this phone. */
export async function DELETE() {
  const res = NextResponse.json({ ok: true });
  res.cookies.delete(PASS_COOKIE);
  return res;
}
