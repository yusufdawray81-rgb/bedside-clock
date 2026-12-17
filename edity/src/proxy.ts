import { NextResponse, type NextRequest } from "next/server";
import { PASS_COOKIE, passcodeToken, safeEqual } from "@/lib/passcode";

// Simple passcode gate so strangers can't burn the free AI quotas.
// If APP_PASSCODE is not set, the app is open (handy for local dev).
export async function proxy(request: NextRequest) {
  const passcode = process.env.APP_PASSCODE;
  if (!passcode) return NextResponse.next();

  const { pathname } = request.nextUrl;
  if (pathname === "/unlock" || pathname === "/api/unlock") return NextResponse.next();

  const cookie = request.cookies.get(PASS_COOKIE)?.value ?? "";
  const expected = await passcodeToken(passcode);
  if (safeEqual(cookie, expected)) return NextResponse.next();

  if (pathname.startsWith("/api/")) {
    return NextResponse.json({ error: "locked" }, { status: 401 });
  }
  const url = request.nextUrl.clone();
  url.pathname = "/unlock";
  url.search = "";
  return NextResponse.redirect(url);
}

export const config = {
  // Skip Next internals and public files (manifest, icons, service worker).
  matcher: ["/((?!_next/|manifest.webmanifest|sw.js|icons/|favicon.ico|robots.txt).*)"],
};
