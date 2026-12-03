# FaithBridge

Live transcription + EN↔ES translation app for Christian services. Project docs are in Spanish (`docs/`, start with `docs/estado.md`).

## Layout
- `app/` — Flutter app (Android + iOS)
- `backend/` — Node.js 22 + TypeScript (Fastify + WebSocket), tests with Vitest
- `db/migrations/` — PostgreSQL/Supabase schema with RLS
- `scripts/`, `website/` — cost model, Fly.io setup, static site generator (Python)

## Backend (`cd backend`)
- Install: `npm ci`
- Typecheck: `npm run typecheck`
- Test: `npm test` (needs PostgreSQL; set `TEST_DATABASE_ADMIN_URL`, see `docs/instalacion-despliegue.md`)
- Build: `npm run build`
- Dev server (simulated providers):
  `APP_ENV=development DATABASE_URL=postgres://localhost/faithbridge SUPABASE_JWT_SECRET=<16+ chars> STT_PROVIDER=fake TRANSLATION_PROVIDER=fake npm run dev`
- Migrate (local only shim): `DATABASE_URL=postgres://localhost/faithbridge npm run db:migrate -- --dev-shim`

## App (`cd app`)
- `flutter pub get && flutter analyze && flutter test`

## Notes
- CI (`.github/workflows/ci.yml`) runs exactly the backend typecheck/test and Flutter analyze/test above.
- `fake` providers mark output `[SIMULATED]`; the server refuses to start with them in staging/production.
- Secrets never go in the repo; variables are listed in `backend/.env.example`.
- Stack-specific ECC skills live in `.claude/skills/`.
