# Edity

Phone-first AI video editor (PWA). Mascot: **Edi** the sun. Full spec: `../EDITY_BUILD_SPEC.md`.

## Run
```bash
npm install
npm run dev     # http://localhost:3000
npm test        # unit tests (vitest)
npm run build
```

## Env vars (Vercel → Project → Settings → Environment Variables)
See `.env.example`. `APP_PASSCODE` turns on the passcode gate; without it the app is open.

## Deploying on Vercel
This app lives in the `edity/` folder of the repo, so set **Root Directory = `edity`** in the Vercel project.

## Phase status
- [x] Phase 0 — Next.js + Tailwind + PWA, passcode gate, Edi, Home, Settings
- [x] Phase 1 — import clips to OPFS, audio extraction in a worker, chunked Groq transcription, transcript view

## Transcription notes
- Audio leaves the phone as 16 kHz mono Opus, up to 4 min per request (WAV, 100 s, if the phone can't encode Opus). Video never leaves the phone.
- Groq free tier (Dec 2026): 10 requests/min, 100/day, 30 min of audio/hour, 2 h/day. Results are cached by audio hash; requests are paced; nothing retries on its own.
- In production `/api/transcribe` refuses to run without `APP_PASSCODE`, so strangers can't use up the quota.
- `GROQ_BASE_URL` can point at a fake server for testing.
