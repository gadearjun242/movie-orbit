# MovieOrbit — AI Studio Master Build Prompt

> **How to use:** Upload `stitch_movieorbit_streaming_app_system.zip` to Google AI Studio with this document. Ask the AI to complete **Phase 0 (inspection and architecture plan) first**. Then have it implement one phase at a time, running the checks listed at the end of each phase. Do not ask it to generate the whole product in one giant step.

---

# ROLE AND PRIMARY GOAL

Act as a senior Android engineer, Node.js backend architect, database engineer, Telegram/TDLib integration specialist, streaming engineer, product designer, QA lead, and security reviewer.

Build **MovieOrbit**, a polished Android movie discovery and viewing application, together with:

1. A native Android application written in **Java**.
2. A secure **JavaScript/Node.js backend**.
3. A responsive **web-based admin panel** for managing movies, Telegram ingestion, metadata, users, recommendations, ads, notifications, and analytics.
4. A reliable Telegram media workflow in which an administrator adds authorised movie files to a private source channel, and the backend bot sends the corresponding Telegram media into each user's own private MovieOrbit channel after the user explicitly connects and authorises it.
5. A maintainable database, offline-first synchronisation, playback progress, downloads, recommendations, push notifications, advertising, analytics, and deployment documentation.

This is a large product. **Plan it, prove risky integrations early, and implement it in small, testable phases.** Do not fake a working integration with hard-coded sample responses. Do not mark a feature complete until it has a working implementation and tests or a clearly documented external setup dependency.

Only process and distribute video files that MovieOrbit has the legal right to distribute. Do not build a tool for copying arbitrary private Telegram content or bypassing Telegram restrictions.

---

# 0. INSPECT THE UPLOADED DESIGN ZIP BEFORE CODING

The uploaded archive is named:

`stitch_movieorbit_streaming_app_system.zip`

Extract it and inspect every HTML file, asset, layout, colour, typography choice, icon, interaction, and responsive behaviour. Treat these files as the visual source of truth for the screens that exist. Do not replace them with a generic template.

The archive currently contains these **11 screen exports**:

1. `01_splash/code.html` — Splash.
2. `03_onboarding_2_find_your_next_favourite/code.html` — Onboarding 2.
3. `04_onboarding_3_your_movie_space_ready/code.html` — Onboarding 3.
4. `05_sign_in_with_telegram/code.html` — Telegram sign-in.
5. `06_telegram_connected/code.html` — Telegram connected/confirmation states.
6. `07_join_the_movieorbit_channel/code.html` — Join MovieOrbit channel.
7. `08_setup_complete/code.html` — Setup complete.
8. `09_home/code.html` — Home.
9. `10_movies_browse/code.html` — Movies browse.
10. `11_search/code.html` — Search.
11. `12_search_results/code.html` — Search results.

The archive contains 11 HTML screen exports. The provided export does **not** include all 23 intended product screens. Do not invent missing designs and pretend they were supplied.

Preserve the design language already present in the export:

- Deep charcoal background: `#0D1117`.
- Raised surface: `#171D26`.
- Secondary surface: `#202833`.
- Signature MovieOrbit orange: `#FF3D00`.
- Secondary orange: `#FF6A36`.
- Primary text: `#F7F8FA`.
- Secondary text: `#A9B0BA`.
- Muted text: `#737D89`.
- Dividers: `#2A323D`.
- Success: `#35C98A`.
- Warning: `#F5B84B`.
- Error: `#F06464`.
- Rounded cards and cinematic 2:3 posters, wide featured artwork, dark gradients over artwork, orange action buttons, and a raised centre Search button in the five-item bottom navigation.

Use Inter or the closest readable equivalent. Keep the app mobile-first and respect Android status/navigation bars, screen cut-outs, edge-to-edge layout, touch target sizes, and accessibility. The reference target is approximately 393 × 852 dp/px; validate smaller and larger Android devices too.

The final Android screens must be native Android layouts, not WebViews that simply display the Stitch HTML. Use the uploaded HTML as the visual reference and recreate the approved interface in native Java Android screens. The admin panel is a separate responsive web application.

## Full app screen inventory to complete

Create and wire all 23 customer-facing screens:

1. Splash.
2. Onboarding 1 — Discover a Universe of Movies.
3. Onboarding 2 — Find Your Next Favourite.
4. Onboarding 3 — Your Movie Space, Ready.
5. Telegram Sign-in.
6. Telegram Connected.
7. Join Official MovieOrbit Channel.
8. Setup Complete.
9. Home.
10. Movies Browse.
11. Search.
12. Search Results.
13. Movie Details.
14. Movie Player.
15. Favorites.
16. Profile.
17. Watch History.
18. My Preferences.
19. Notifications.
20. Settings.
21. Connected Telegram Account / Personal Channel.
22. About MovieOrbit.
23. Help & Support.

Also create the important variations: loading, empty, no internet, error, retry, success, unavailable movie, expired Telegram link, channel connection pending, download paused, insufficient storage, player buffering, player error, and deleted/unavailable media. These are states of the screens, not reasons to create unrelated designs.

---

# 1. CRITICAL TELEGRAM FEASIBILITY AND SECURITY RULES

Do not make false assumptions about Telegram permissions.

## 1.1 Two separate Telegram capabilities

A normal Telegram Login Widget / Telegram login approval identifies the user to MovieOrbit. It does **not** grant a backend permission to create channels, read the user's channels, or post videos into the user's account.

Creating a Telegram channel is a user-account operation. Telegram's MTProto method `channels.createChannel` is available to users, not bots. TDLib is Telegram's full client library and has Java bindings; it supports a user-authorised client session and a `createNewSupergroupChat` operation for a channel.

Therefore separate these product actions clearly:

- **MovieOrbit sign-in:** identify the MovieOrbit account with Telegram and establish a backend account.
- **Connect Telegram for a personal MovieOrbit channel:** a separate, clearly explained permission step. Use TDLib on the Android device if the user chooses automatic channel creation. The user must understand that this uses a full Telegram client session with broad Telegram account capabilities, not a narrow permission token.

Never claim that ordinary Telegram login silently grants channel-creation permission.

## 1.2 Recommended personal-channel flow

Implement the following flow only after a working technical proof-of-concept and a privacy/security review:

1. User signs into MovieOrbit.
2. Show a separate explanation screen: “Create your private MovieOrbit channel in Telegram”. Explain exactly what will happen: MovieOrbit will create one private channel in the user's Telegram account and add the official MovieOrbit bot as an administrator with only the rights needed to post movie messages. Explain that the channel belongs to the user and that the user can disconnect it at any time.
3. Obtain explicit consent with a clear checkbox or confirmation action. Never preselect consent.
4. Use the official TDLib Java client on Android for the Telegram account session. Handle Telegram's real authorisation states. Do not build a fake OTP screen that merely sends passwords or codes to the MovieOrbit backend. Never transmit Telegram phone login codes or two-step verification passwords to the MovieOrbit backend.
5. Keep the TDLib user session on the device in TDLib's local encrypted storage, protected by a key managed through Android Keystore. Do not upload the TDLib database, session key, phone login code, or two-step password to MovieOrbit servers.
6. Create a **private** channel with a clear name such as `MovieOrbit — My Movies`. Do not create a public channel, expose a public username, or change the user's other Telegram settings.
7. Add the configured MovieOrbit bot to that channel as an administrator, granting only the minimum posting rights required. Do not grant rights to add administrators, delete arbitrary user messages, change channel information, or manage subscribers unless an explicitly justified feature requires them.
8. Prove the channel-to-account link. Do not trust a channel ID sent by the Android client alone. Use a backend-generated, cryptographically random, single-use pairing nonce with a short expiry. The TDLib client posts the nonce into the new channel. The bot webhook receives the channel post, verifies the nonce, and binds that Telegram channel ID to the already-authenticated MovieOrbit user. Mark the nonce used and reject replay attempts.
9. The backend bot posts a short welcome message after the channel has been verified.
10. The Android app observes the channel through TDLib, finds MovieOrbit messages, and uses the relevant Telegram media file identifiers to prepare playback or download.
11. Provide channel connection status, retry, disconnect, reconnect, and a clear “Remove MovieOrbit bot” instruction/action. On disconnect, stop sending new movie messages and revoke the backend link. Never silently remove user content.

Use current official TDLib documentation and Telegram API terms during implementation. If the user denies permission, has no Telegram session, cancels, or Telegram rejects channel creation, let the person continue with an explicitly supported manual-link fallback or explain that this feature is not available on that device. Do not lock unrelated browsing features behind optional full-account access unless the product owner explicitly configures that requirement.

## 1.3 API ID / API Hash / Bot Token

There are different credentials. Never mix them up:

- `TELEGRAM_BOT_TOKEN`: backend-only secret. Store in Vercel/worker environment variables. Never return it from an API, place it in Android resources, or commit it.
- `TELEGRAM_API_ID` and `TELEGRAM_API_HASH`: TDLib application credentials used to initialise the Telegram client. TDLib running on Android needs them in the client initialisation parameters. A value compiled into an APK or returned to a client is extractable; do not claim that storing it only in the backend `.env` protects it while the Android app uses TDLib directly. Use a dedicated MovieOrbit Telegram application ID, keep build configuration out of source control, restrict access to the build pipeline, and document this exposure accurately. Do not put per-user Telegram sessions in backend environment variables.
- `TELEGRAM_SOURCE_CHANNEL_ID`: backend environment/config secret or protected admin setting identifying the MovieOrbit-owned source channel.
- `TELEGRAM_WEBHOOK_SECRET`: random secret used to verify webhook requests.

Never use one shared Telegram user session for all customers. Never ask users to send their Telegram login codes to support or to an admin.

## 1.4 Bot-based media distribution

Use one MovieOrbit bot for both the MovieOrbit-owned source channel and user-owned destination channels, where Telegram's current rules permit it:

- Admin posts an authorised video in the configured MovieOrbit source channel.
- The bot must be correctly added to that source channel so its webhook receives the new channel post.
- Backend records the bot's `file_id`, `file_unique_id`, source message ID, MIME/type, size, duration, width/height when available, caption, and source timestamp.
- Use the **same bot** to post that Telegram-hosted media into the verified user's destination channel by reusing the bot's `file_id`, rather than downloading and uploading the same video for every user.
- If the file ID cannot be reused, handle the documented Telegram error and route it to an appropriate worker; do not assume every file can be downloaded through the ordinary Bot API.
- Store message IDs and channel IDs only in the protected database. Do not expose raw Telegram file references or internal identifiers as public app URLs.
- Implement per-user/channel delivery queues, retries, idempotency, backoff on `429`/`FLOOD_WAIT`, and deduplication. Do not send duplicate movie posts after a retry.

The Telegram Bot API currently documents a 20 MB `getFile` download limit and 50 MB limits for ordinary bot uploads, while re-sending an already Telegram-hosted file by the same bot's `file_id` has different behaviour. Verify the current Bot API documentation before making decisions based on these limits. Do not download/relay a large video through a Vercel function.

## 1.5 Streaming from the user's Telegram channel

The Android app uses its own authorised TDLib session to access the user's verified private MovieOrbit channel. The app must only read the MovieOrbit channel it created/linked, not browse private chats or unrelated channels.

Implement a playback proof-of-concept before building the full player:

- Find the MovieOrbit video message in the user's channel.
- Resolve its TDLib file object and total size.
- Test partial file retrieval using TDLib's documented `downloadFile` offset/limit support or an equivalent supported TDLib file mechanism.
- Implement a Media3/ExoPlayer-compatible custom `DataSource` that can fetch/cache aligned file chunks and serve the requested byte ranges. It must support seeking, cancellation, retries, and concurrent range reads safely.
- If reliable progressive playback cannot be demonstrated for the selected media formats, do not fake streaming. Fall back to a clear “Preparing video” state and download the file to local storage before playback, while keeping the architecture ready for the streaming proof-of-concept to be improved.
- Never expose the Telegram bot token, user session, Telegram file reference, or private channel ID to an untrusted web page.

Use AndroidX Media3/ExoPlayer for playback and a proper foreground playback service / media session when playback continues in the background. Preserve resume position, speed, subtitles, audio selection where available, and orientation changes.

---

# 2. TECHNICAL ARCHITECTURE

Create a clear architecture diagram and document why every service exists. Prefer a modular monolith at the start; do not introduce microservices without a measurable reason.

## 2.1 Android application

- Native Android project.
- Language: **Java only** for application code. Do not silently convert core app code to Kotlin.
- Use current stable Android Gradle Plugin and compatible SDK versions; state chosen versions in README and do not use obsolete dependencies.
- Use XML layouts / ViewBinding or another well-supported native approach. The UI must reproduce the Stitch design, not embed it as a WebView.
- Architecture: MVVM or a similarly testable layered architecture.
- Navigation component or a well-structured navigation controller.
- Repository pattern for data sources.
- Room database for durable local structured data.
- DataStore or encrypted SharedPreferences for small preferences and non-sensitive app settings. Use Android Keystore for encryption keys. Never store a Telegram login code or password.
- WorkManager for persistent background downloads and sync where appropriate; foreground service/user-initiated transfer approach where required by current Android rules.
- AndroidX Media3/ExoPlayer for playback.
- Firebase Cloud Messaging for pushes.
- Glide/Coil equivalent with a Java-compatible setup for poster images.
- Use `ConnectivityManager` to detect connectivity and queue sync safely.

Important: **Android does not use browser `localStorage` as its application database.** Interpret the offline-first requirement as Room + secure local preferences + a durable outbox/sync queue. Do not use WebView localStorage as the source of truth.

## 2.2 Backend

- JavaScript Node.js backend using a stable supported LTS release.
- Use Express or Fastify with modular route/controller/service/repository layers.
- Validate every request with a schema library.
- REST API with versioning, for example `/api/v1/...`.
- Centralised error handling, structured logs, request IDs, rate limiting, and health/readiness endpoints.
- API is stateless. Do not use local filesystem storage as a persistent database on serverless functions.
- Use a durable task queue for Telegram fan-out, metadata refresh, FCM sends, and analytics aggregation.
- Make webhook handlers short: validate, deduplicate, persist, enqueue, and return. Do not run long video processing inside webhook requests.

## 2.3 Admin website

- Responsive web admin panel using React/Next.js with JavaScript.
- Separate admin authentication from ordinary customer access.
- Role-based access: Owner, Admin, Content Manager, Analyst, Support. Assign least privilege.
- Protect admin login with strong authentication/MFA where supported.
- Destructive actions require a confirmation step and must be audited.

## 2.4 Data services

Use a managed **PostgreSQL** database for relational data. Choose a provider only after comparing current free-tier limits, connection pooling, backups, data region, and terms. Supabase or Neon may be evaluated; do not assume a free tier can support a large production user base.

Optional Redis-compatible service for cache, rate limits, distributed locks, and queues. If the selected queue provider is unavailable, document a durable alternative; never silently replace a durable queue with in-memory arrays.

Use object storage/CDN for poster images, banners, generated thumbnails, and ad creatives. Do not store movie binaries in Postgres. Do not use the Vercel deployment filesystem as permanent media storage.

## 2.5 Vercel deployment reality

Vercel can host the admin web frontend and short stateless API endpoints. It is **not** the long-running Telegram media worker, a permanently connected TDLib process, or a reliable large-video streaming server. Vercel functions have finite execution durations and are terminated when their maximum duration is reached. The Hobby plan is intended for personal, non-commercial use and has lower limits than paid plans.

Recommended separation:

- Vercel: customer/admin web assets if needed, admin web app, short REST endpoints, auth callbacks, webhook validation/enqueue, and short cron trigger endpoints.
- Managed PostgreSQL: users, catalogue, history, metadata, ads, notifications, and analytics records.
- Durable queue/cache: background jobs, retry state, idempotency locks, rate limits.
- Always-on or job-capable worker host: Telegram Bot API orchestration, TDLib/MTProto worker if required, metadata refresh jobs, media verification, ad asset processing, and large tasks.
- Android device: TDLib user session and personal-channel media download/playback.

Do not promise that a Vercel free plan can serve an unlimited user base or host all processing. Include a deployment decision table with a low-cost development setup and a production upgrade path. Verify Vercel's current plan terms before deployment, particularly if ads or revenue make the app commercial.

---

# 3. DATABASE AND DATA MODEL

Design the schema before implementing endpoints. Use migrations, foreign keys, constraints, indexes, and timestamps. Use UUIDs or another safe opaque identifier for public API IDs. Store timestamps in UTC.

At minimum plan tables/collections for:

- `users`: id, Telegram user ID, display name, username, photo URL, account status, created/updated timestamps, deletion state.
- `user_devices`: device ID, app version, FCM token, platform, last active, revoked timestamp.
- `telegram_connections`: user ID, connection status, linked-at, disconnected-at, consent version, consent timestamp, minimal channel reference metadata.
- `telegram_channels`: user ID, Telegram channel ID, title, verification status, bot membership status, linked timestamp, last verified timestamp. Encrypt sensitive references if required.
- `telegram_pairing_challenges`: hashed nonce, user ID, expiry, used timestamp, channel ID after verification.
- `movies`: internal ID, title, original title, synopsis, release date/year, runtime, genres, languages, age rating, popularity, status, metadata provider ID, poster/backdrop keys, rating fields, created/updated timestamps.
- `movie_people`: people and role/character associations, cast and crew ordering, profile artwork references.
- `movie_assets`: media source reference, Telegram source channel/message/file IDs, file_unique_id, duration, size, MIME type, codec/container, resolution, processing status, authorised status. Keep private references out of public APIs.
- `user_movie_deliveries`: user ID, movie ID, destination channel, Telegram message ID, state, attempts, last error, timestamps. Unique constraint prevents duplicate delivery.
- `favorites`: user ID, movie ID, created time; unique user/movie pair.
- `watch_sessions`: user ID, movie ID, session ID, started/ended times, device ID, watched seconds, completion state, last position, playback state.
- `watch_progress`: user ID, movie ID, position milliseconds, duration milliseconds, updated-at, device ID, version. Unique user/movie pair unless product needs per-profile progress.
- `user_preferences`: preferred genres, languages, notification preferences, privacy choices, updated-at.
- `recommendation_impressions` and `recommendation_feedback`: user/movie/source/rank/action/time.
- `notifications`: user ID, type, title, body, deep-link target, read state, sent/delivered/opened timestamps.
- `notification_devices` or FCM token table with token rotation and last-seen state.
- `ad_campaigns`, `ad_creatives`, `ad_placements`, `ad_rules`, `ad_impressions`, `ad_clicks`, `ad_skips`.
- `analytics_events`: event ID, user ID where consented, movie ID, session ID, type, timestamp, minimal properties, ingestion source.
- `admin_users`, `admin_roles`, `admin_audit_logs`.
- `metadata_refresh_jobs`, `telegram_ingestion_jobs`, `job_attempts` or equivalent queue job tables if required by chosen queue provider.

## Database quality rules

- Add indexes for common queries: movie status/release date/popularity, genre, title search, favorites by user, watch progress by user, sessions by movie/date, delivery queue status, FCM token by user, and events by movie/time.
- Use cursor/keyset pagination for large lists. Avoid unbounded offsets for high-volume event tables.
- Use transactions for operations that must update several related records.
- Use idempotency keys and unique constraints for Telegram updates, deliveries, analytics events, and payment/ad actions if added later.
- Batch writes and aggregate analytics; do not insert every player time tick into a massive event row stream.
- Partition or archive high-volume raw analytics when evidence shows it is needed. Define retention and deletion policies.
- Keep movie metadata separate from user activity. Do not duplicate full movie descriptions into every user row.
- Never use a single global counter as the source of truth for unique views.

---

# 4. OFFLINE-FIRST AND SYNC DESIGN

The app should open quickly and stay usable when the network is slow or temporarily unavailable.

## Local-first data

Store locally in Room:

- Movie catalogue cache and poster references.
- Favourites.
- User preferences.
- Recently viewed movies.
- Watch progress and playback session outbox.
- Notification inbox cache.
- Download queue and local media state.
- Pending analytics events (only if analytics consent is enabled).

Use a durable outbox table for writes created offline. Each outbox entry needs a unique ID, action type, payload, created-at, attempt count, next retry time, and result status.

## Sync rules

- On launch, render cached content immediately, then refresh in the background.
- Use incremental APIs (`updated_since`, cursor, version) instead of downloading the entire catalogue each time.
- Batch pending writes and retry with exponential backoff + jitter.
- Use idempotency keys so retrying a favourite or watch event does not duplicate it.
- For watch progress, prefer the most recent valid `updated_at`/version. Protect against an older offline device overwriting newer progress. Define conflict resolution and test two-device conflicts.
- Server is authoritative for global movie metadata, official availability, account state, ads, and notification campaigns.
- Device is authoritative for current unsynced interactions and local download status until synced.
- Do not assume device local data is secure merely because it is local. Encrypt sensitive tokens and protect files according to the threat model.
- Add logout behaviour: clear account-sensitive cached records and tokens, stop account sync, but ask before deleting user-downloaded videos.

---

# 5. MOVIE ADMIN PANEL AND TELEGRAM INGESTION

Build the content pipeline so an admin can add a movie without manually coding a database row.

## 5.1 Admin dashboard

Show:

- Total catalogue count.
- Movies available, processing, needs metadata, failed ingestion, unpublished.
- Daily/weekly/monthly unique viewers and plays.
- Total watch hours and completion percentage.
- Downloads and favourites.
- Top movies by unique views, watch time, completion, and favourites.
- Active users and notification delivery stats.
- Ad impressions, completions, skips, clicks, and revenue fields if the business later adds revenue tracking.
- Worker health, stuck jobs, webhook health, metadata refresh failures, Telegram delivery failures.

When there are **zero movies**, show an intentional empty dashboard with a clear “Add your first movie” action and setup checklist. Never show broken charts, NaN, fake production data, or endless spinners.

## 5.2 Add a movie from Telegram

Admin configures one MovieOrbit-owned private source channel. The MovieOrbit bot is added to the channel with the minimum required ability to receive media post updates. Admin sends an authorised video to that channel.

Ingestion flow:

1. Telegram webhook receives `channel_post`.
2. Verify webhook secret/header and validate update structure.
3. Deduplicate by Telegram `update_id`, source chat ID, message ID, and file unique ID.
4. Accept supported video/document formats and reject unsupported or suspicious files with a clear admin error.
5. Extract available title/caption/filename, Telegram file ID, file unique ID, size, MIME, duration, width, height, and thumbnail if available.
6. Create an admin draft movie/asset record. Do not automatically publish incomplete or ambiguous matches.
7. Offer an admin “Match movie metadata” search action.
8. Show the likely match and let admin confirm it. Never attach metadata to a movie solely because the title text looks similar.
9. Fetch movie metadata and artwork using an approved movie-data provider.
10. Admin can edit title, display title, description, genres, year, runtime, age rating, cast, crew, character names, profile images, poster, backdrop/banner, trailer, language, rating source, tags, and availability.
11. Preview the final Movie Details screen and poster cards before publish.
12. On publish, enqueue delivery to eligible linked user channels. Do not block the admin page while sending to every user.
13. Track each delivery and retry safely.

Allow admin to add a movie manually when no Telegram post has been ingested. Allow duplicate detection and merge/relink workflows.

## 5.3 Metadata source and daily refresh

Prefer an official movie metadata API such as **TMDB** for title matching, synopsis, genres, release date, runtime, cast/crew, person images, posters, backdrops, and external IDs, subject to its current API and commercial licensing terms. Keep the metadata provider behind a service interface so it can be replaced.

Do **not** scrape IMDb pages, use headless browsers to extract IMDb ratings, or build an unlicensed online IMDb database. IMDb's own help page restricts its downloadable datasets to personal/non-commercial usage and says data mining/scraping is not permitted; commercial use requires a suitable licence. If MovieOrbit needs an IMDb rating, use a licensed provider or omit that field. Keep rating source and retrieval timestamp explicit. Never label a TMDB rating as an IMDb rating.

Daily refresh requirements:

- When a movie is first matched, fetch metadata immediately.
- Schedule a refresh approximately every 24 hours for published movies, using a durable job queue and provider rate limits.
- Refresh only fields controlled by the provider; do not overwrite admin edits without a deliberate merge policy.
- Cache API responses and avoid repeated identical lookups.
- Retry transient failures with backoff, stop retrying permanent invalid IDs, and show admin a clear refresh status.
- Support “Refresh now” on the movie admin page.
- Store `metadata_checked_at`, provider ID, and field-level provenance.
- If a provider field disappears, do not erase a manually edited field automatically.

## 5.4 Per-movie admin detail page

Create tabs such as:

- Overview.
- Metadata & cast.
- Artwork & trailers.
- Telegram source and delivery status.
- Availability and publication.
- Analytics.
- Ad performance.
- Audit history.

Per-movie analytics should include date-filtered line charts for unique viewers, starts, valid views, total watch minutes/hours, average watch duration, completion rate, drop-off curve by video position, replays, favorites, downloads, ad impressions/completions/skips/clicks, and delivery failures. Clearly define every metric and the date range. Provide CSV export only to authorised admin roles.

Do not expose private user data to every content manager. Use aggregates by default; access to identifiable user-level records should be restricted, justified, audited, and disclosed in the privacy policy.

---

# 6. PLAYER, WATCH TRACKING, AND VIEW COUNTS

Use AndroidX Media3/ExoPlayer in Java. The player must support:

- Play/pause.
- Seek bar and accurate elapsed/total time.
- Resume from saved position.
- Fullscreen/rotation and system UI handling.
- Volume where appropriate.
- Playback speed options.
- Subtitle selection when tracks exist.
- Audio track selection when multiple tracks exist.
- Loading, buffering, reconnecting, file unavailable, permission expired, and Telegram rate-limit states.
- Picture-in-picture/background playback only where supported and explicitly configured.
- Continue watching and next/related movie actions.
- Prevent accidental close while downloading or saving progress.

## Watch tracking events

Track events such as:

- `playback_started`.
- `playback_resumed`.
- `playback_paused`.
- `playback_seeked`.
- `playback_buffering_started` / `playback_buffering_ended`.
- `playback_position_checkpoint`.
- `playback_completed`.
- `playback_error`.
- `movie_favorited` / `movie_unfavorited`.
- `movie_download_started` / `movie_download_completed` / `movie_download_failed`.
- `ad_started` / `ad_completed` / `ad_skipped` / `ad_clicked`.

Send progress checkpoints every 20–30 seconds while playing and on pause, seek, app background, activity close, and playback completion. Throttle writes; do not send a network request every frame or every second.

Use a per-playback-session UUID and event UUID for idempotency. Buffer events locally when offline and batch-sync later. Do not lose the last known position if the app is force-closed; update Room frequently and sync opportunistically.

## Define a valid view

Do not count a view on every page open or play-button click. Define it explicitly. Suggested default:

- One **valid view** when a user has watched at least 30 seconds of content, or 25% of a short video if the runtime is below 30 seconds.
- Count at most one unique viewer per user/movie per rolling 24-hour window for the unique-view metric.
- Track playback starts separately from valid views.
- Track total watch time separately and cap impossible jumps or duplicate client events.
- Exclude ad playback time from movie watch time.
- Replays can increase play sessions and watch time but should not silently increase unique viewers.
- Show definitions/tooltips in admin analytics.

Treat client analytics as untrusted input. Validate event types, timestamps, session ownership, plausible progress, and request frequency. Do not let a client send arbitrary user IDs to write another user's analytics.

---

# 7. DOWNLOADS AND ANDROID NOTIFICATIONS

Downloads must work in the background and remain understandable to the user.

Use TDLib downloads and Android WorkManager/foreground work following current Android guidance. Use a foreground notification for long-running user-visible downloads. Consider Android's current user-initiated data transfer requirements and Android 16 job quota behaviour before selecting the exact service type.

Download UI and notification:

- Movie poster and title.
- Progress percentage and downloaded/total size when known.
- Current state: queued, connecting, downloading, paused, retrying, completed, failed, canceled.
- Actions: pause, resume, cancel; open movie when completed.
- Group multiple downloads under a MovieOrbit download notification where appropriate.
- Use a stable notification ID per download and update rather than creating a new notification every few seconds.
- Ask for notification permission at a relevant moment on Android versions that require it; do not block a download silently if the user declines.

Handle:

- App process killed or device restarted.
- Network lost or network changes from Wi-Fi to mobile.
- User chooses Wi-Fi only.
- User pauses/cancels.
- Duplicate download requests.
- Telegram rate limits / expired file references.
- Insufficient storage.
- File deleted/unavailable in Telegram.
- User disconnects Telegram during a download.
- Destination file already exists.
- Interrupted partial file and safe resume.
- App upgrade/database migration.
- Android battery optimisation and background restrictions.

Use a temporary file then atomically rename only after checksum/size validation. Never mark partial data completed. Clean up incomplete files safely and offer a storage-management screen. Keep download records in Room and sync only metadata/status to the backend when needed; never upload downloaded movie binaries to your own database.

Use Firebase Cloud Messaging for push notifications. FCM has a no-cost messaging product, but monitor all other Firebase, network, and hosting costs. Push payloads should contain minimal data and a safe notification/deep-link identifier, not private media URLs or personal details.

---

# 8. RECOMMENDATION SYSTEM

Build a transparent, explainable first version; do not claim to have a machine-learning model unless one is actually built and evaluated.

Signals:

- Selected genres and languages.
- Favorite movies.
- Movies watched for meaningful duration.
- Completion rate and repeat watches.
- Movie rating and popularity.
- Release freshness.
- Cast/director affinity when metadata is reliable.
- Search and click interest, with suitable privacy controls.
- Explicit “Not interested” feedback.

Suggested ranking score (tune from real data):

`score = 0.30 * genre_affinity + 0.20 * popularity_norm + 0.15 * rating_norm + 0.15 * freshness_norm + 0.10 * cast_director_affinity + 0.10 * user_activity_affinity`

Normalise each input to 0–1, handle missing values, and document the formula. Adjust weights by experiments, not guesses alone. Add penalties for movies the user has marked not interested in or already completed. Avoid repeatedly recommending the same franchise or cast; enforce genre and title diversity.

Cold start:

- New account: trending and top-rated mix, plus optional genre selection.
- No watch history: use selected genres and popular releases.
- Empty catalogue: show a proper MovieOrbit empty-catalogue state, not fake recommendations.
- Returning account: blend personal affinity with fresh/popular catalogue items.

Generate recommendations server-side, cache short-term, and refresh after meaningful user activity or catalogue changes. Keep user-specific recommendations paginated and exclude unpublished/unavailable titles.

---

# 9. FIREBASE PUSH NOTIFICATIONS AND DEEP LINKS

Use FCM for push delivery and a server-side notification inbox for history/read state. Use topic messages only for broad non-sensitive announcements; use token-targeted or segmented sends for personalised recommendations.

Notification types:

- New movie release/addition.
- A movie matching preferred genres.
- New movie from a followed actor/director if configured.
- Continue watching reminder only with consent and a sensible frequency cap.
- Download complete/failed.
- Account/channel connection issue.
- Important service notice.

Rules:

- Ask for notification permission contextually; allow user to disable categories independently.
- Respect quiet hours, timezone, daily caps, and cooldowns.
- Do not spam users for every movie upload. Batch a digest when a lot of content is added.
- Remove invalid/expired FCM tokens and update tokens after app reinstall.
- Store notification event and delivery result so the admin panel can report failures.
- Never include a Telegram channel identifier, raw file ID, private stream link, phone number, or other sensitive data in a push payload.

Deep-link navigation:

- New movie → Movie Details for that exact published movie ID.
- New genre collection → the relevant filtered browse page.
- Continue watching → Player at the saved position, after checking availability.
- Download complete → Downloads or Movie Details.
- Channel connection issue → Telegram Account/Channel screen.
- Generic announcement → a configured in-app destination.

Validate every deep link. If the movie was removed, unpublished, or is not available to the user, show a friendly unavailable state and route to Home. If user is signed out, store the intended destination and continue there after successful login. Do not navigate to an arbitrary URL from an untrusted notification payload.

---

# 10. CUSTOM ADVERTISING SYSTEM — NOT GOOGLE ADS

Build MovieOrbit's own ad management system so ads can be added later without changing app code. Do not integrate Google AdMob or Google Ads unless the product owner specifically requests it later.

## 10.1 Admin ad manager

Admin can create/edit/pause/archive campaigns and upload:

- Banner image ads.
- Short video ads.
- Optional companion banner/CTA.

Fields:

- Campaign name and advertiser.
- Creative type and secure asset URL.
- Click-through URL (HTTPS and allowlisted/validated).
- Start/end dates and timezone.
- Enabled/paused status.
- Priority and rotation weight.
- Audience/genre/language targeting where consented.
- Placement: home banner, browse/search card, pre-roll, mid-roll.
- Skip eligibility and skip-after seconds.
- Frequency cap per user/day and per playback session.
- Maximum impressions and campaign budget fields for future billing.
- Fallback creative when no campaign matches.

Store creatives in object storage/CDN, not Vercel's file system. Validate MIME type, file size, aspect ratio, duration, and URL. Scan uploads where available. Do not allow arbitrary script/HTML ads in the native app.

## 10.2 Required playback ad schedule

Implement the following default interpretation of the requested ad rule, and make it configurable from admin:

- Optional one pre-roll before movie content begins.
- The first mid-roll becomes due at **10 minutes of actual movie content time**.
- Maximum **3 mid-roll breaks per playback session**.
- Never schedule a mid-roll in the **final 10 minutes** of the movie.
- Spread remaining mid-roll breaks through the available middle section, respecting a configurable minimum spacing (default 12 minutes).
- If a movie is too short to fit a break safely, reduce the number of mid-rolls or show none. Never put an ad in the final 10 minutes merely to reach the maximum.
- Do not count ad duration as movie watch time.

Use **media timeline position**, not wall-clock time, for ad scheduling. Skipping or seeking must not bypass a due ad:

- If the user seeks forward across an unplayed ad marker, pause at the marker and play the due ad before allowing playback to continue to the requested destination.
- If a single seek crosses multiple markers, queue due breaks in order but never exceed the maximum of 3 mid-roll breaks.
- Once a break has been served in a playback session, seeking backward must not show it again in that same session.
- If the player resumes after app restart, restore the session's served-ad markers from durable local state and reconcile them with the server.
- If a user skips an ad after its configured skip delay, record it as skipped; do not report it as completed.
- Respect creative duration and campaign frequency caps.
- Show a clear “Advertisement” label and visible skip countdown/action.
- Ads must not imitate system dialogs or hide close/skip controls.

Use Media3 ad insertion/ad media-source support where suitable, or a well-defined player orchestration layer. Keep ad scheduling separate from the UI. Unit-test timeline calculations for 20-minute, 45-minute, 90-minute, and 180-minute movies, plus seek-forward/backward, resume, repeated taps, and app restart.

Offline playback:

- If an eligible ad creative has been cached under the campaign's offline rules, it may be used and its impression synced later.
- If no ad can be served offline, follow a clearly documented offline policy (default: do not block a legally downloaded movie solely because an ad server is unreachable). Do not claim an ad impression when no ad was played.

## 10.3 Ad analytics

Track requests, fills, starts, completed views, skips, clicks, errors, and campaign frequency. Deduplicate using a playback session ID + ad break ID + creative ID. Validate events server-side and avoid counting player refresh/retries as separate completed impressions.

## 10.4 README instructions for enabling ads later

Create a README section named **“Enable and manage MovieOrbit ads”** that explains:

1. Where to upload banner/video creative assets.
2. Where to create a campaign in the admin panel.
3. Which placements are supported.
4. How skip delay and frequency caps work.
5. How to turn ads off globally or pause one campaign.
6. Which optional environment variables are needed for the creative CDN/storage.
7. How to run the app when no ad provider/creative has been configured (ads gracefully disabled; no crash or blank player).
8. How to add a future third-party ad provider behind an interface without changing the player business logic.

---

# 11. CUSTOMER-FACING SCREEN REQUIREMENTS

Keep the 23-screen inventory and build all screens in a consistent design system.

## First launch and Telegram setup

- Splash: logo animation, short and non-blocking.
- Onboarding 1–3: SVG/vector-style illustrations, smooth subtle animation, page indicators, Next/Skip, reduced-motion alternative.
- Telegram sign-in: explain what Telegram provides; do not ask the backend to store phone code/password.
- Telegram connected: display only permitted profile details.
- Join official MovieOrbit channel: clearly distinguish this official announcement channel from the user's personal MovieOrbit video channel.
- Personal channel connection screen: separate explanation and explicit consent for full TDLib access, create channel, add bot, pairing verification, success, retry, disconnect.
- Setup complete: CTA to explore movies.

## Home

Follow the provided Home design: MovieOrbit wordmark, search shortcut, featured movie hero, Trending Now, Recommended for You, New Releases, Top Rated, poster cards, favourite hearts, and five-item bottom navigation. Render content from the real catalogue API and Room cache. The featured CTA depends on actual movie availability.

## Movies / Search / Results

- Browse genres, filters, sort, responsive poster grid.
- Search suggestions, recent searches, clear search, popular searches.
- Persist the search query between Search and Results.
- Debounce requests and cancel stale queries.
- Support empty/no results/offline/error states.

## Movie Details

Show poster/backdrop, title, release year, rating with source, runtime, genres, synopsis, cast/crew/characters, language, trailer when available, favourites, similar titles, and availability. Show Play only if the corresponding authorised Telegram media has been delivered and verified in the user's channel. Explain unavailable content simply; do not make metadata presence equal video availability.

## Player

Build a clean landscape player with portrait-safe controls, custom TDLib-backed media source, resume, seek, subtitles/audio, quality only if genuine variants exist, buffering/error states, ads, analytics, and background service. Do not render fake quality options.

## Favorites / Profile / History / Preferences / Notifications / Settings

- Favorites grid and helpful empty state.
- Profile with display name/avatar, linked Telegram state, menu navigation.
- Watch history with resume progress and clear-history confirmation.
- Preferences for genres/languages and notification choices.
- Notification inbox with read/unread state and deep-link navigation.
- Settings for theme, playback, privacy, account, channel, help, and logout.
- About screen includes data provider attributions.
- Help screens explain Telegram sign-in vs personal channel access in plain language.

## Zero-catalogue and zero-history states

The app must work when there are zero movies, zero recommendations, zero favourites, and zero viewing history. Display curated empty states with a useful next action. Do not seed fake production catalogue entries. Development demo data must be isolated from production and clearly marked.

---

# 12. ADMIN WEBSITE SCREEN REQUIREMENTS

Create a separate admin design system that matches MovieOrbit branding but prioritises data clarity.

Minimum admin pages:

1. Admin sign-in and MFA.
2. Overview dashboard.
3. Movie catalogue table with search/filter/status.
4. Telegram source channel settings and bot/webhook health.
5. Ingestion inbox (new Telegram files awaiting review).
6. Add/edit movie form.
7. Metadata search/match screen.
8. Artwork and cast/crew editor.
9. Movie preview and publish screen.
10. Per-movie analytics dashboard.
11. User list and user detail with privacy restrictions.
12. User/channel delivery status and retry controls.
13. Recommendation rules and notification campaigns.
14. Ad campaigns and creative upload manager.
15. Global app settings and feature flags.
16. Admin users/roles.
17. Audit log.
18. Job queue/worker errors and system health.

All admin tables need pagination, search, filters, loading, no-results, and error states. Destructive actions require confirmation. Every important change should be recorded in an audit log with admin ID and timestamp.

---

# 13. SECURITY, PRIVACY, AND ABUSE PREVENTION

Implement security from the beginning rather than adding it at the end.

- Enforce HTTPS in production.
- Keep secrets only in the appropriate deployment environment or secure Android build configuration. Commit `.env.example`, never real `.env` files or credentials.
- Use short-lived access tokens and refresh-token rotation/revocation for backend sessions.
- Validate Telegram Login Widget/authorization proof server-side if used. Verify cryptographic hash, timestamp freshness, and replay window. Never trust an unsigned Telegram user ID from the app.
- If TDLib is used, maintain a separate, explicit consent record and never send the user session to the backend. Use a one-time proof challenge to link the Telegram ID to the MovieOrbit user.
- Verify Telegram webhook secret and deduplicate every update.
- Rate-limit login, pairing, search, metadata refresh, notification, ad and analytics endpoints.
- Use parameterised queries/ORM safely; prevent SQL injection, path traversal, SSRF, unsafe redirects, XSS in admin fields, and insecure direct object references.
- Strict CORS allowlist. Do not use wildcard credentialed CORS.
- Validate admin roles on every server-side admin route, not merely by hiding buttons.
- Protect admin sessions with secure, HttpOnly, SameSite cookies where applicable.
- Encrypt sensitive integration credentials at rest; restrict their access to workers that need them.
- Avoid logging access tokens, bot tokens, Telegram codes, full private channel IDs, raw ad URLs with secrets, or personal data.
- Add request ID and safe structured logs; redact PII.
- Have account deletion and Telegram unlink flows. Explain retention and remove personal identifiers according to the published policy and legal requirements.
- Obtain consent for personalised recommendations/analytics where required. Offer preference controls and data deletion.
- Ensure users can disconnect the personal channel; stop future deliveries immediately and remove server-side channel linkage.
- Do not use Telegram data to train ML models.
- Make rights and availability state auditable. Do not deliver a movie to a user unless it is approved for publication.

---

# 14. ENVIRONMENT VARIABLES AND CONFIGURATION

Create `.env.example` with placeholders only and document where each value comes from. Never fabricate production values.

Suggested backend variables (adjust to the chosen stack):

```env
NODE_ENV=development
APP_BASE_URL=http://localhost:3000
API_BASE_URL=http://localhost:3000/api/v1
DATABASE_URL=
DATABASE_POOL_URL=
REDIS_URL=
JWT_ACCESS_SECRET=
JWT_REFRESH_SECRET=
TELEGRAM_BOT_TOKEN=
TELEGRAM_BOT_USERNAME=
TELEGRAM_WEBHOOK_SECRET=
TELEGRAM_SOURCE_CHANNEL_ID=
TMDB_API_KEY=
TMDB_BASE_URL=https://api.themoviedb.org/3
FCM_PROJECT_ID=
FCM_SERVICE_ACCOUNT_JSON_BASE64=
MEDIA_CDN_BASE_URL=
AD_ASSET_BUCKET=
AD_ASSET_BASE_URL=
ADMIN_BOOTSTRAP_EMAIL=
ADMIN_BOOTSTRAP_PASSWORD=
CRON_SECRET=
SENTRY_DSN=
```

Do not require every optional service to run the project locally. Validate required values at startup and show a clear error with the missing variable name, without printing the secret value.

For Android TDLib build settings, use local ignored configuration such as `local.properties` or CI secret variables for `TELEGRAM_API_ID` and `TELEGRAM_API_HASH`. Explain that values embedded in the APK can be extracted. Never store a user's TDLib session or login code in those settings.

Admin bootstrap must be one-time and documented; do not leave a default public admin password in production.

---

# 15. API DESIGN REQUIREMENTS

Design and document endpoints before connecting the app. Example groups:

- `/auth/telegram/*` — begin/complete/refresh/revoke identity session.
- `/users/me`, `/users/me/preferences`, `/users/me/devices`.
- `/telegram/channel/*` — create pairing challenge, verify link status, unlink, reconnect.
- `/movies`, `/movies/{id}`, `/movies/{id}/availability`, `/movies/{id}/related`.
- `/search` with cursor and filters.
- `/favorites` CRUD.
- `/history`, `/progress`, `/sessions`.
- `/downloads` metadata/status if needed; actual video bytes remain on Telegram/device flow.
- `/recommendations`.
- `/notifications`, `/notifications/{id}/read`.
- `/ads/decision`, `/ads/events`.
- `/analytics/events` batch ingest.
- `/webhooks/telegram`.
- `/admin/*` for catalogue, metadata, users, analytics, ads, campaigns, and settings.
- `/health`, `/ready`.

Every endpoint needs authentication/authorisation, validation, pagination, standard error codes, safe logging, and tests. Never trust `userId` supplied in a request body when it should come from the authenticated session.

---

# 16. PERFORMANCE AND SCALABILITY

Optimise for multiple concurrent users, but do not claim infinite scale or premature microservices.

- Cache popular movie metadata and catalogue responses with versioned keys and invalidation.
- Use image thumbnails and appropriately sized poster/backdrop variants.
- Lazy-load poster images and paginate all grids/lists.
- Compress JSON responses where useful.
- Use database connection pooling correctly with serverless functions.
- Add compound indexes based on real query patterns.
- Queue per-user Telegram media delivery; limit fan-out concurrency and respect Telegram rate limits.
- Make job retries idempotent and use dead-letter handling for repeated failures.
- Do not send a new movie to every user synchronously in the admin request.
- Batch FCM notifications and respect send limits/quiet hours.
- Aggregate analytics asynchronously; do not render admin graphs from millions of raw events on every page view.
- Set reasonable API timeouts, retry only safe idempotent requests, and use circuit breakers where a provider is unreliable.
- Track p50/p95 API latency, error rate, worker queue age, Telegram delivery success, playback startup time, and crash-free sessions.
- Provide load-test scripts and target assumptions; report measured results rather than invented performance numbers.

---

# 17. TESTING AND ACCEPTANCE CRITERIA

Create automated tests and a manual QA checklist.

## Android tests

- App launches with empty local DB and zero movies.
- Onboarding completion is persisted.
- Telegram sign-in cancellation/failure/retry works.
- Channel consent denial does not create a channel.
- TDLib session stays on device and is not sent to backend.
- Channel creation and bot addition work in a test account.
- Pairing nonce cannot be replayed or linked to another account.
- Movie cards show Play only when delivered/available.
- Favorites work offline and sync once online.
- Watch progress saves on pause, seek, background, and forced process termination as far as Android allows.
- Two devices resolve progress conflicts correctly.
- Playback starts, seeks forward/backward, resumes, buffers, and handles missing media.
- Streaming DataSource works with partial files, repeated range requests, cancellation, and seek.
- Downloads survive process death/reboot and show accurate notifications.
- No-storage, no-network, revoked Telegram session, invalid file, and Telegram rate limit states are handled.
- Deep links navigate to the intended movie/position or a safe fallback.

## Backend tests

- Auth signature verification and stale/replayed auth rejection.
- Role-based access on every admin endpoint.
- Telegram webhook secret validation and duplicate update handling.
- Channel pairing nonce expiry, replay, wrong-user and wrong-channel rejection.
- Source file ingestion and duplicate movie detection.
- Same bot file ID delivery to multiple user channels and idempotent retry.
- Delivery queue retries and dead-letter handling.
- Metadata provider errors, rate limits, cache, and 24-hour refresh schedule.
- Progress/event batch idempotency.
- Unique view rules and 24-hour unique viewer aggregation.
- Notification token rotation and deep-link validation.
- Ad schedule and event deduplication.
- Account unlink/delete and privacy data cleanup.

## Ads test matrix

Test movies of 8, 20, 45, 90 and 180 minutes; pre-roll enabled/disabled; no campaigns; skipped ads; seek across one/multiple breaks; seek backwards; pause/resume; app restart; offline playback; expired campaign; duplicate player callbacks; ad media failure; and a final-10-minute boundary. Prove no more than three mid-roll breaks per playback session and none in the final 10 minutes.

## Admin QA

- First-time empty dashboard.
- Add first Telegram file.
- Metadata exact match and wrong-match prevention.
- Manual override, poster, backdrop, cast and character data edits.
- Publish/unpublish and user delivery.
- Per-movie analytics date filters.
- User role restrictions.
- Pause/enable ads and verify app behaviour.
- Notifications and deep-link destination.
- Failed jobs retry and audit log.

---

# 18. REQUIRED PHASED IMPLEMENTATION PLAN

**Do not build the entire product in one generation.** Work through these phases in order. At the end of each phase provide: files changed, features completed, tests run and results, known limitations, environment values needed, and exact next phase. Do not claim a test passed if it was not run.

## Phase 0 — Asset audit, feasibility, and architecture plan

- Extract and inspect the Stitch ZIP.
- List every actual HTML screen and asset.
- Map provided design files to the 23-screen inventory and identify missing screens.
- Produce architecture diagram, folder structure, data flow, Telegram consent model, ad schedule, database outline, deployment plan, and risk register.
- Prove feasibility of TDLib Java on the target Android build environment and the per-user channel creation + bot posting + TDLib file retrieval path.
- Write short Architecture Decision Records for: Telegram login vs full TDLib access; per-user destination channel; backend/worker deployment; database; metadata provider; streaming approach; ad schedule.
- Do not write the full application yet.

## Phase 1 — Repository and project foundation

- Create Android Java project, Node.js backend, admin web project, database migration structure, shared API contract, `.env.example`, README, lint/test setup, and CI/build instructions.
- Configure logging, validation, error handling, health checks, security headers and environment validation.
- Ensure the Android app builds and the backend/admin apps start with local placeholder services.

## Phase 2 — Native Android design system and navigation

- Recreate the supplied screens from the HTML reference.
- Implement shared colours, typography, buttons, poster cards, movie hero, bottom navigation, loading skeletons, empty states, error banners and dialogs.
- Build all missing screens in the same visual style.
- Wire navigation with local mock repositories only where backend endpoints do not yet exist. Mark mock data clearly and isolate it from production.

## Phase 3 — Backend, database, authentication, offline-first sync

- Implement database schema and migrations.
- Implement Telegram identity verification and backend account sessions.
- Implement Room cache, repositories, sync outbox and conflict handling.
- Implement movies/search/favorites/preferences/history/progress APIs.
- Add authentication, validation, pagination, indexes, rate limits and tests.

## Phase 4 — Telegram TDLib and personal-channel proof-of-concept

- Implement the TDLib Java integration on a dedicated branch/feature flag.
- Demonstrate real Telegram user authorisation, local session persistence, explicit consent, private channel creation, adding the MovieOrbit bot with minimal posting rights, one-time channel pairing, webhook verification, and bot posting of a harmless test message.
- Demonstrate that user login codes/passwords and TDLib session data never reach the backend.
- Write recovery, disconnect, revoke, and manual fallback flows.
- Do not proceed to mass delivery until the proof-of-concept works with test accounts and has been reviewed for Telegram API terms and privacy/security.

## Phase 5 — Admin panel and movie ingestion

- Build admin authentication/RBAC.
- Connect the MovieOrbit source channel bot webhook.
- Ingest a video post into a draft record.
- Build metadata matching, manual correction, cast/crew/artwork editor, movie preview and publish.
- Implement durable per-user delivery queue and bot posting to verified user channels.
- Add delivery status/retry UI and empty catalogue state.

## Phase 6 — Media playback and streaming proof-of-concept

- Implement TDLib channel message discovery.
- Build/test the TDLib-backed Media3 DataSource with partial byte downloads and seeking.
- Validate common MP4 codecs/container combinations and file expiry/error handling.
- Add player UI, resume, progress events, background media session and fallback download-before-play mode.
- Do not move forward until playback is reliable on real Android devices.

## Phase 7 — Downloads and offline mode

- WorkManager/foreground download workflow.
- Progress notifications and actions.
- Pause/resume/cancel/retry, local storage management, atomic completion, restart recovery, Wi-Fi-only option, download list and offline playback.

## Phase 8 — Analytics and recommendations

- Event model and offline batch ingestion.
- Valid view definitions, unique viewers, watch time, completion and drop-off calculations.
- Recommendation score and cold-start behaviour.
- Per-movie analytics dashboard and date filters.

## Phase 9 — Custom ads

- Admin creative upload and campaign setup.
- Banner placements.
- Preroll and midroll scheduler.
- Enforce first mid-roll after 10 content minutes, maximum three mid-rolls, none in final ten minutes, and no seek-based bypass.
- Track impressions/completion/skip/click and add unit/integration tests.
- Verify the no-ad configuration works cleanly.

## Phase 10 — Notifications and deep links

- FCM setup.
- Notification inbox and preferences.
- New movie/recommendation campaigns, quiet hours, frequency caps, token cleanup and analytics.
- Test all deep links from killed/background/foreground app states.

## Phase 11 — Admin analytics, account controls, hardening

- Complete admin users, delivery controls, audit logs, worker health, metadata refresh controls, ads, notification campaign management and system settings.
- Implement privacy controls, account/channel disconnect, account deletion and data-retention jobs.
- Perform security review and fix issues.

## Phase 12 — Performance, QA, and deployment

- Run unit, integration, Android instrumentation, end-to-end and load tests.
- Profile app start, image memory, player startup, scrolling, database queries and background jobs.
- Configure staging and production environments.
- Document Vercel and worker hosting separately, DB backup/restore, webhook setup, Telegram bot configuration, source channel configuration, FCM setup, TMDB attribution, ad management and rollback.
- Do a production-readiness checklist. Do not describe a free plan as production-ready for a large commercial service without measured evidence and plan-limit verification.

---

# 19. REQUIRED README AND HANDOVER DOCUMENTATION

Create a thorough `README.md` and supporting docs. README must include:

1. Product overview and screenshots.
2. Actual repository structure.
3. Prerequisites and exact setup commands.
4. Android Java build and run steps.
5. Node.js backend setup.
6. Admin website setup.
7. Database creation and migrations.
8. `.env.example` reference table explaining each variable and where to obtain it.
9. Telegram BotFather setup, bot token storage, source channel setup, webhook configuration and test procedure.
10. TDLib Android setup, API ID/hash build configuration, security limitations, explicit consent, local session storage and channel link procedure.
11. Test how a source channel video becomes a movie draft, how admin metadata is matched, and how it is delivered to a user's private channel.
12. How playback and chunked TDLib retrieval work; explain any fallback to full download.
13. FCM setup and notification deep links.
14. TMDB integration, licence/attribution requirements and About screen credit.
15. **Enable and manage MovieOrbit ads** guide described in Section 10.4.
16. Local development with zero movies and safe demo data.
17. Deployment: Vercel web/API vs database vs worker. Explain why Vercel functions are not used for long video/worker tasks.
18. Monitoring, backups, migrations, queues, retries, account deletion, and incident recovery.
19. Known limitations and a production-readiness checklist.

Also create:

- `docs/ARCHITECTURE.md`
- `docs/TELEGRAM_INTEGRATION.md`
- `docs/MEDIA_PIPELINE.md`
- `docs/ADS.md`
- `docs/ANALYTICS.md`
- `docs/SECURITY_AND_PRIVACY.md`
- `docs/DEPLOYMENT.md`
- `docs/TESTING.md`

Do not put real passwords, bot tokens, API hashes, webhook secrets, database credentials, FCM private keys, or production channel IDs in documentation or git history.

---

# 20. FINAL INSTRUCTIONS TO AI STUDIO

Start by completing **Phase 0 only**. Inspect the uploaded ZIP files and report:

1. The exact list/count of screens found.
2. A mapping from the supplied Stitch screens to the 23-screen inventory.
3. Which screens still need to be designed.
4. The proposed app/backend/admin folder structure.
5. The architecture diagram and data flow.
6. The exact Telegram identity + TDLib + private-channel consent flow.
7. The main technical risk in TDLib-backed progressive playback and how you will prove it.
8. The data model and key indexes.
9. The phased delivery plan, test plan and deployment separation.
10. Any current provider limits or licensing assumptions that need confirmation.

Then implement **one phase at a time**. Keep the app visually faithful to the supplied design. Use plain language in customer-facing screens; do not show backend, database, API, file ID, token, endpoint, worker, queue, or server jargon to movie viewers.

When a real external credential or account setup is required, create the integration point, `.env.example`, and exact README instructions. Do not invent credentials, pretend an integration is connected, or silently substitute mock data for a production operation. If a feature is blocked by the AI Studio environment, explain precisely what is blocked, implement the safe interface/abstraction, and give the exact manual steps needed to complete it in Android Studio or the selected deployment environment.

**Priority order:** secure user consent and Telegram feasibility → reliable media delivery/playback → durable data and sync → correct analytics → downloads → admin workflow → ads → recommendations and notifications → final polish and scale testing.

The finished product must be understandable to an ordinary movie viewer, secure for the user's Telegram account, robust when the catalogue is empty or the network fails, and maintainable by another developer after handover.

---

# OFFICIAL REFERENCE LINKS FOR IMPLEMENTATION

Use these official pages as the starting point and re-check them during implementation because limits and SDKs may change:

- Telegram Login Widget: https://core.telegram.org/widgets/login/
- Telegram Bot API: https://core.telegram.org/bots/api
- Telegram API Terms of Service: https://core.telegram.org/api/terms
- Telegram `channels.createChannel` (user-only method): https://core.telegram.org/method/channels.createChannel
- TDLib getting started and user authorization: https://core.telegram.org/tdlib/getting-started
- TDLib Java API: https://core.telegram.org/tdlib/Java_API
- TDLib create channel: https://core.telegram.org/tdlib/docs/classtd_1_1td__api_1_1create__new__supergroup__chat.html
- TDLib partial download: https://core.telegram.org/tdlib/docs/classtd_1_1td__api_1_1download__file.html
- Android long-running WorkManager work: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running
- Android media playback: https://developer.android.com/media/media3
- Firebase Cloud Messaging: https://firebase.google.com/docs/cloud-messaging
- Firebase pricing: https://firebase.google.com/pricing
- Vercel Functions limits: https://vercel.com/docs/functions/limitations
- Vercel Hobby plan: https://vercel.com/docs/plans/hobby
- TMDB FAQ and attribution: https://developer.themoviedb.org/docs/faq
- IMDb data usage restrictions: https://help.imdb.com/article/imdb/general-information/can-i-use-imdb-data-in-my-software/G5JTRESSHJBBHTGX

Do not treat any numeric provider limit quoted in this prompt as permanent. Verify it against the current official documentation before deployment.
