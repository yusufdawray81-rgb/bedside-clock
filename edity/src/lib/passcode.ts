// Passcode gate helpers. Works in the proxy (edge) and in route handlers (node).
export const PASS_COOKIE = "edity_pass";

export async function passcodeToken(passcode: string): Promise<string> {
  const data = new TextEncoder().encode(`edity:${passcode}`);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

/** Constant-time-ish string compare so we don't leak the token by timing. */
export function safeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
