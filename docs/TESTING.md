# Testing Guide

## Automated Verification Suites

- **Backend (Lint + 8 HTTP/Security Integration Tests)**:
  ```bash
  npm --prefix backend run lint && npm --prefix backend test
  ```
- **Admin Web (Production Vite Bundle)**:
  ```bash
  npm --prefix admin-web run build
  ```
- **Android (Kotlin/Compose Compilation + JVM Unit Tests)**:
  ```bash
  gradle :app:assembleDebug
  gradle :app:testDebugUnitTest \
    --tests "com.example.AdPlaybackSchedulerTest" \
    --tests "com.example.NetworkAndDeepLinkTest" \
    --tests "com.example.PhaseTwoStateTest" \
    --tests "com.example.SecurityBuildConfigTest" \
    --tests "com.example.ExampleUnitTest"
  ```

## Live Environment & Hardware Matrix (Requires External Credentials)

Because this workspace runs headless without physical Android hardware, MongoDB Atlas credentials, or live Telegram API credentials, run the end-to-end device tests below once you configure `backend/.env` and `app/google-services.json`:
- Real Telegram Login signature verification & MTProto personal channel creation/disconnect.
- Real Telegram Bot channel copy delivery (`POST /api/v1/admin/deliveries/:movieId/queue`).
- Progressive Media3 playback + Byte-Range seeking against real Telegram video streams and offline downloaded `.mp4` verification.
- FCM push notification delivery when app is closed, backgrounded, and foregrounded.
