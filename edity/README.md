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
