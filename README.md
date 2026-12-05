# MovieOrbit

MovieOrbit is an offline-first Android movie discovery and streaming platform backed by a stateless Node.js REST API, MongoDB database, background worker service, responsive web admin dashboard, and a privacy-first personal Telegram channel media workflow.

## Architecture Overview

- **Android Client (`app/`)**: Native Android application built with Jetpack Compose, Material 3, Room, DataStore, Android Keystore (`DeviceCryptoVault`), WorkManager, AndroidX Media3/ExoPlayer, and Firebase Cloud Messaging.
- **Node.js REST API (`backend/src/app.js`)**: Stateless Express API (`/api/v1`) with Helmet security headers, strict CORS allowlist, Zod schema validation, rate limiting, PII-redacted structured logs, and MongoDB readiness checks. Designed for short-lived serverless deployment (e.g. Vercel).
- **Background Worker (`backend/src/worker.js`)**: Long-running worker process for Telegram source-channel ingestion fan-out, daily TMDB metadata refresh, FCM batch delivery, and analytics aggregation.
- **Admin Web Dashboard (`admin-web/`)**: Responsive React + Vite web portal styled in MovieOrbit dark charcoal (`#0D1117`) and orange (`#FF3D00`).

## Critical Security Model: Backend-Only Telegram API Credentials

- **`TELEGRAM_API_ID` and `TELEGRAM_API_HASH` live strictly in `backend/.env`** and are **never** compiled into or persisted on Android devices.
- **`TELEGRAM_BOT_TOKEN` and `TELEGRAM_WEBHOOK_SECRET`** are strictly server-only secrets.
- **On-Device Encrypted Session Storage**: User authentication tokens and device-bound Telegram session envelopes are encrypted on the Android device using **Android Keystore (`AES/GCM/NoPadding`, 256-bit key)** via `DeviceCryptoVault` and stored in app-private DataStore.
- **No Fake Password/Code Forms**: MovieOrbit never collects Telegram phone login codes or 2FA passwords in app forms or backend logs.

## Repository Structure

- `app/` — Android client (`com.example` namespace, `com.aistudio.movieorbit.mvorbt` applicationId)
- `backend/` — Node.js + Express + MongoDB (Mongoose) API & worker
- `admin-web/` — React + Vite responsive Admin Dashboard
- `docs/` — Detailed architecture, Telegram integration, media pipeline, ads, analytics, security, deployment, and testing guides

## Prerequisites

- Android Studio / JDK 11+ (Gradle 9 / AGP 9.1.1)
- Node.js 20+ (tested on Node v22)
- MongoDB 6+ or MongoDB Atlas cluster
- Optional for production worker queues: Redis

## Quick Start

### 1. Backend (Node.js + MongoDB)

```bash
cd backend
cp .env.example .env
# Fill in MONGODB_URI, JWT secrets, and backend-only Telegram secrets
npm install
npm run migrate:indexes
npm test
npm run dev
```

### 2. Admin Web Dashboard

```bash
cd admin-web
cp .env.example .env
npm install
npm run dev
```

### 3. Android App

Open the root project in Android Studio or build from the root workspace:

```bash
gradle :app:assembleDebug :app:testDebugUnitTest
```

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

## Enable and Manage MovieOrbit Ads

1. **Creative Upload**: Upload approved banner images or short MP4 video creatives in Admin -> Ad Campaigns (stored in object storage/CDN, never Vercel disk).
2. **Campaign Creation**: Configure campaign name, advertiser, HTTPS click-through URL, active date window, priority weight, and target genres/languages.
3. **Supported Placements**: Home banner, Browse/Search card, Pre-roll (before content), and Mid-roll.
4. **Mid-Roll Rules & Skip Delay**: First mid-roll triggers at **10:00 of movie content time**, maximum **3 mid-roll breaks** per playback session, **never in the final 10:00**, minimum **12:00** spacing, and **no seek-bypass**. Skip action appears after the configured `skipAfterSeconds` delay.
5. **Global & Campaign Toggles**: Pause individual campaigns or disable ads globally from Admin -> System & Feature Flags.
6. **Optional CDN Variables**: Set `AD_ASSET_BUCKET` and `AD_ASSET_BASE_URL` in `backend/.env`.
7. **Zero-Ad Behavior**: When no ad provider or active campaign is configured, `/api/v1/ads/decision` returns no breaks and the Media3 player starts movie playback immediately with zero errors.
8. **Future 3rd-Party Provider Integration**: Implement the `AdDecisionProvider` interface in the Android playback module and backend `ads` service without modifying player UI code.

## TMDB Attribution

This product uses the TMDB API but is not endorsed or certified by TMDB.
