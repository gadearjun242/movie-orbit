# MovieOrbit

MovieOrbit is an offline-first Android movie discovery and streaming platform backed by a stateless Node.js REST API, MongoDB database, background worker service, responsive web admin dashboard, and a privacy-first personal Telegram channel media workflow.

## Architecture Overview

- **Android Client (`app/`)**: Native Android application built with Jetpack Compose, Material 3, Room (`MovieOrbitDatabase`), DataStore, Android Keystore (`DeviceCryptoVault`), WorkManager (`SyncOutboxWorker`, `MovieDownloadWorker`), AndroidX Media3/ExoPlayer (`Media3PlaybackManager`), custom `AdPlaybackScheduler`, and Firebase Cloud Messaging (`MovieOrbitMessagingService`).
- **Node.js REST API (`backend/src/app.js`)**: Stateless Express API (`/api/v1`) with Helmet security headers, strict CORS allowlist, Zod validation, rate limiting, PII-redacted structured logs, authenticated Byte-Range streaming proxy (`/api/v1/movies/:id/stream`), and MongoDB readiness checks.
- **Background Worker (`backend/src/worker.js`)**: Long-running worker process for Telegram delivery fan-out (`retry_after` flood-wait safe), 24h TMDB metadata refreshes (preserving `adminApproved` edits), FCM push notifications, and analytics rollups.
- **Admin Web Dashboard (`admin-web/`)**: Responsive React + Vite control plane styled in MovieOrbit dark charcoal (`#0D1117`) and orange (`#FF3D00`) with in-memory JWT storage, TMDB search/import, Telegram ingestion matching, personal-channel delivery triggers, custom ad campaign scheduling, analytics charts, and push notification dispatch.

## Critical Security Model: Backend-Only Telegram API Credentials

- **`TELEGRAM_API_ID` and `TELEGRAM_API_HASH` live strictly in `backend/.env`** and are **never** compiled into or persisted on Android devices.
- **`TELEGRAM_BOT_TOKEN` and `TELEGRAM_WEBHOOK_SECRET`** are strictly server-only secrets.
- **On-Device Encrypted Session Storage**: User authentication tokens and device-bound Telegram session envelopes are encrypted on Android using **Android Keystore (`AES/GCM/NoPadding`, 256-bit key)** via `DeviceCryptoVault`.
- **No Fake Password/Code Forms**: MovieOrbit never collects Telegram phone login codes or 2FA passwords in app forms or backend logs.

## Repository Structure

- `app/` — Android client (`com.example` namespace, `com.aistudio.movieorbit.mvorbt` applicationId)
- `backend/` — Node.js + Express + MongoDB (Mongoose) API & worker
- `admin-web/` — React + Vite responsive Admin Dashboard
- `docs/` — Detailed architecture, Telegram integration, media pipeline, ads, security, deployment, and testing guides

## Prerequisites

- Android Studio / JDK 11+ (Gradle 9 / AGP 9.1.1)
- Node.js 20+ (tested on Node v22)
- MongoDB 6+ or MongoDB Atlas cluster

## Quick Start & Local Development

### 1. Backend API & Worker (`backend/`)

```bash
cd backend
cp .env.example .env
# Fill in MONGODB_URI, JWT secrets (>=32 chars), and backend-only Telegram credentials
npm install
npm run migrate:indexes
npm run lint
npm test
npm run dev
# In a separate terminal for background deliveries & daily TMDB refresh:
npm run worker
```

### 2. Admin Web Dashboard (`admin-web/`)

```bash
cd admin-web
cp .env.example .env
npm install
npm run dev
```

First-run admin account setup:
- Set `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD` in `backend/.env`, **OR**
- Leave them blank and claim the initial `SUPER_ADMIN` account directly on first visit to the Admin Dashboard login screen.

### 3. Android App (`app/`)

1. (Optional for live FCM push): Place your Firebase `google-services.json` inside `app/` matching `applicationId = "com.aistudio.movieorbit.mvorbt"`. The project builds cleanly without it (`MissingGoogleServicesStrategy.WARN`).
2. Build & run unit tests from the workspace root:

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest --tests "com.example.AdPlaybackSchedulerTest" --tests "com.example.NetworkAndDeepLinkTest" --tests "com.example.PhaseTwoStateTest" --tests "com.example.SecurityBuildConfigTest" --tests "com.example.ExampleUnitTest"
```

3. Inside the Android app **Settings -> Backend server**, configure your reachable API URL (defaults to `http://10.0.2.2:3000/api/v1` for the Android Emulator).

## Environment Variables (`backend/.env.example`)

| Variable | Required | Description & Where to Obtain |
| --- | --- | --- |
| `MONGODB_URI` | Prod | MongoDB connection string from MongoDB Atlas or local `mongod`. |
| `MONGODB_DB_NAME` | No | Database name (default `movieorbit`). |
| `JWT_ACCESS_SECRET` | Prod | Random >=32-byte secret for short-lived access JWTs. |
| `JWT_REFRESH_SECRET` | Prod | Random >=32-byte secret for refresh token rotation. |
| `SESSION_ENVELOPE_KEY` | Prod | Server-side envelope key for wrapping ephemeral Telegram setup artifacts. |
| `TELEGRAM_API_ID` | Prod | From https://my.telegram.org — **backend-only, never placed in Android**. |
| `TELEGRAM_API_HASH` | Prod | From https://my.telegram.org — **backend-only, never placed in Android**. |
| `TELEGRAM_BOT_TOKEN` | Prod | From `@BotFather` in Telegram. |
| `TELEGRAM_BOT_USERNAME` | Prod | Bot username without `@` (used for admin promotion). |
| `TELEGRAM_WEBHOOK_SECRET` | Prod | Random secret verified on `X-Telegram-Bot-Api-Secret-Token`. |
| `TELEGRAM_SOURCE_CHANNEL_ID` | Prod | Private MovieOrbit source channel ID where authorized movies are posted. |
| `TMDB_API_KEY` | Optional | TMDB v3 API key from https://www.themoviedb.org/settings/api. |
| `FCM_PROJECT_ID` | Optional | Firebase project ID for push notifications. |
| `FCM_SERVICE_ACCOUNT_JSON_BASE64` | Optional | Base64-encoded Firebase service account JSON. |
| `AD_ASSET_BASE_URL` | Optional | Public CDN base URL for custom banner/video ad creatives. |
| `ADMIN_BOOTSTRAP_EMAIL` | Setup | Initial admin login email for one-time bootstrap. |
| `ADMIN_BOOTSTRAP_PASSWORD` | Setup | Initial admin password (rotate after first login). |

## Production Deployment (Vercel + Always-On Worker)

- **Vercel (Stateless API + Admin Web)**: Deploy `backend/src/app.js` and `admin-web/dist/`. Short-lived HTTP endpoints and Telegram webhook ingestion fit within serverless execution limits. Trigger scheduled TMDB refreshes via `POST /api/v1/system/cron/tmdb-refresh` with `CRON_SECRET` if running without the worker loop. Note: Vercel Hobby prohibits commercial monetization.
- **Always-On Worker (Railway / Fly.io / VPS)**: Run `node src/worker.js` to execute Telegram channel delivery fan-out, handle Telegram flood-wait backoffs, and maintain 24h metadata sync.

## Custom Advertisement System & Ad Provider Integration

1. **Placements Supported**: `BANNER_HOME`, `BANNER_DETAILS`, `VIDEO_PREROLL`, and `VIDEO_MIDROLL`.
2. **Playback Mid-Roll Rules (`com.example.ads.AdPlaybackScheduler`)**:
   - Maximum **1 pre-roll** at content start (`<= 1.5s`).
   - First mid-roll eligible at **10:00 of movie content time**.
   - Minimum **12:00** spacing between mid-rolls; maximum **3 mid-rolls** per playback session.
   - **Never** triggers in the final **10:00** of runtime.
   - Room-backed `AdSessionStateEntity` prevents replaying ads after buffering, backward/forward seeks, or app restarts.
3. **Zero-Ad Resilience**: When no campaigns are active, `/api/v1/ads/eligible` returns `ads: []` and playback proceeds with zero ads and zero UI placeholders.
4. **Integrating an Alternative Ad Provider**: Implement `com.example.ads.AdDecisionProvider` in the Android client (and optionally adapt `/api/v1/ads/eligible` in `backend/src/routes/ads.routes.js`) without modifying `MoviePlayerScreen.kt`.

## Common Troubleshooting

- **Backend returns HTTP 503 on `/ready`**: Verify `MONGODB_URI` is set and reachable, and check firewall IP allowlists in MongoDB Atlas.
- **Files up to 2 GB streaming**: Large feature films (up to Telegram's 2 GB free limit) stream directly on-device from your personal Telegram channel using TDLib + Media3 (`TdlibStreamingDataSource`) without hitting the 20 MB Bot API `getFile` limit or proxying bytes through the backend server.
- **Admin login loses session on full page reload**: Intentional security control—admin JWTs are kept strictly in React memory (`admin-web/src/api/client.js`) and never persisted to `localStorage`.

## TMDB Attribution

This product uses the TMDB API but is not endorsed or certified by TMDB.
