# Deployment Separation (Vercel + Worker + MongoDB)

- **Vercel (Stateless API & Admin Web)**: Hosts `admin-web/` static build and `backend/src/app.js` short REST + webhook enqueue endpoints. Do not run long-running MTProto/TDLib workers or video relays inside Vercel functions. Note: Vercel Hobby is non-commercial only; upgrade to a commercial plan before monetizing with ads.
- **Always-On Worker (`backend/src/worker.js`)**: Deploy to Railway, Fly.io, or a VPS for Telegram delivery fan-out, daily TMDB refresh, FCM batching, and analytics rollups.
- **Database**: Managed MongoDB (e.g., MongoDB Atlas) with `npm run migrate:indexes` run during release CI.
