# MovieOrbit Architecture

## Component Separation

1. **Android Client (`app/`)**: Jetpack Compose + Material 3 UI, Room offline cache & Sync Outbox, Android Keystore `DeviceCryptoVault`, WorkManager, and Media3 player. Never contains `TELEGRAM_API_ID`, `TELEGRAM_API_HASH`, or `TELEGRAM_BOT_TOKEN`.
2. **Stateless REST API (`backend/src/app.js`)**: Runs on Vercel or Node host. Handles auth, catalogue queries, search, sync batches, pairing challenge issuance, and short Telegram webhook ingestion.
3. **Background Worker (`backend/src/worker.js`)**: Runs on an always-on host (Railway / Fly.io / VPS). Executes Telegram bot `file_id` delivery fan-out, MTProto operations, daily TMDB refreshes, FCM sends, and analytics rollups.
4. **MongoDB (`backend/src/db/indexes.js`)**: Authoritative persistent store for users, channels, movies, assets, deliveries, watch progress, ads, notifications, and analytics.
5. **Admin Web App (`admin-web/`)**: Separate React/Vite dashboard communicating exclusively via RBAC-authenticated `/api/v1/admin/*` endpoints.
