# Telegram Integration & Security Architecture

## Why Backend-Only `TELEGRAM_API_ID` & `TELEGRAM_API_HASH`

Per MovieOrbit security policy, `TELEGRAM_API_ID` and `TELEGRAM_API_HASH` are kept strictly in `backend/.env` and are **never** shipped inside the Android APK or stored on user devices.

## Separation of Sign-In and Personal Channel Access

1. **MovieOrbit Sign-In**: Uses verified Telegram identity proof (cryptographic hash verification using `TELEGRAM_BOT_TOKEN` on the backend with strict `auth_date` replay window).
2. **Personal Channel Setup (Explicit Consent)**:
   - User reviews a dedicated consent screen explaining private channel creation and minimal bot admin rights (`can_post_messages`, `can_edit_messages`).
   - Backend MTProto service initiates a QR login token (`tg://login?token=...`) approved inside the user's official Telegram app—never collecting phone codes or 2FA passwords in MovieOrbit forms.
   - Upon approval, the personal channel is created, the MovieOrbit bot is promoted, and a single-use pairing nonce posted to the channel proves ownership via bot webhook.
   - Any retained session envelope returned to the device is wrapped using Android Keystore AES-256-GCM (`DeviceCryptoVault`).
3. **Authorized Media Distribution**:
   - Admin uploads authorized films to `TELEGRAM_SOURCE_CHANNEL_ID`.
   - Backend records the bot's `file_id` and `file_unique_id` and delivers to verified user channels by reusing `file_id` (subject to rate limits and `FLOOD_WAIT` backoff).
