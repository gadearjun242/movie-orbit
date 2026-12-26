import mongoose from 'mongoose';

const { Schema } = mongoose;

const UserSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    telegramUserId: { type: String, required: true, unique: true },
    displayName: { type: String, required: true },
    username: { type: String, default: '' },
    avatarUrl: { type: String, default: '' },
    accountStatus: { type: String, enum: ['ACTIVE', 'SUSPENDED', 'DELETED'], default: 'ACTIVE' },
    lastActiveAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'users' }
);

const UserDeviceSchema = new Schema(
  {
    userId: { type: String, required: true },
    deviceId: { type: String, required: true },
    platform: { type: String, default: 'android' },
    appVersion: { type: String, default: '1.0.0' },
    fcmToken: { type: String, default: '' },
    refreshTokenHash: { type: String, default: '' },
    lastSeenAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'user_devices' }
);

const TelegramConnectionSchema = new Schema(
  {
    userId: { type: String, required: true, unique: true },
    telegramUserId: { type: String, required: true },
    status: { type: String, enum: ['CONNECTED', 'DISCONNECTED', 'REVOKED'], default: 'CONNECTED' },
    encryptedSessionEnvelope: { type: String, default: '' },
    connectedAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'telegram_connections' }
);

const TelegramChannelSchema = new Schema(
  {
    userId: { type: String, required: true, unique: true },
    telegramChannelId: { type: String, default: '' },
    channelTitle: { type: String, default: 'MovieOrbit — My Movies' },
    botUsername: { type: String, default: '' },
    status: {
      type: String,
      enum: ['NOT_CREATED', 'AWAITING_QR_APPROVAL', 'VERIFYING_NONCE', 'CONNECTED', 'ACTION_NEEDED', 'DISCONNECTED'],
      default: 'NOT_CREATED'
    },
    consentAcceptedAt: { type: Date },
    botPermissionsVerified: { type: Boolean, default: false }
  },
  { timestamps: true, collection: 'telegram_channels' }
);

const TelegramPairingChallengeSchema = new Schema(
  {
    userId: { type: String, required: true },
    deviceId: { type: String, default: '' },
    kind: { type: String, enum: ['LOGIN', 'PAIRING'], default: 'PAIRING' },
    nonceHash: { type: String, required: true, unique: true },
    qrTokenId: { type: String, default: '' },
    claimCodeHash: { type: String, default: '' },
    telegramUser: {
      id: { type: String, default: '' },
      firstName: { type: String, default: '' },
      lastName: { type: String, default: '' },
      username: { type: String, default: '' },
      chatId: { type: String, default: '' }
    },
    status: {
      type: String,
      enum: ['PENDING', 'QR_APPROVED', 'CONFIRMED', 'CONSUMED', 'VERIFIED', 'EXPIRED'],
      default: 'PENDING'
    },
    expiresAt: { type: Date, required: true }
  },
  { timestamps: true, collection: 'telegram_pairing_challenges' }
);

const MovieSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    tmdbId: { type: Number, sparse: true },
    title: { type: String, required: true },
    originalTitle: { type: String, default: '' },
    synopsis: { type: String, default: '' },
    releaseYear: { type: Number, default: 2025 },
    releaseDate: { type: String, default: '' },
    runtimeMinutes: { type: Number, default: 0 },
    genres: { type: [String], default: [] },
    language: { type: String, default: 'English' },
    ageRating: { type: String, default: 'NR' },
    rating: { type: Number, default: 0 },
    ratingSource: { type: String, default: 'TMDB' },
    popularity: { type: Number, default: 0 },
    posterUrl: { type: String, default: '' },
    backdropUrl: { type: String, default: '' },
    trailerUrl: { type: String, default: '' },
    director: { type: String, default: '' },
    cast: {
      type: [
        new Schema(
          {
            id: String,
            name: String,
            characterName: String,
            role: String,
            profileUrl: String
          },
          { _id: false }
        )
      ],
      default: []
    },
    status: { type: String, enum: ['DRAFT', 'PUBLISHED', 'UNAVAILABLE', 'ARCHIVED'], default: 'DRAFT' },
    isFeatured: { type: Boolean, default: false },
    adminApproved: { type: Boolean, default: false },
    metadataRefreshedAt: { type: Date, default: null }
  },
  { timestamps: true, collection: 'movies' }
);

const MovieAssetSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    movieId: { type: String, default: '' },
    sourceChatId: { type: String, required: true },
    sourceMessageId: { type: Number, required: true },
    fileId: { type: String, required: true },
    fileUniqueId: { type: String, required: true },
    fileName: { type: String, default: '' },
    mimeType: { type: String, default: 'video/mp4' },
    fileSizeBytes: { type: Number, default: 0 },
    durationSeconds: { type: Number, default: 0 },
    sha256Checksum: { type: String, default: '' },
    qualityLabel: { type: String, default: 'HD' },
    isDefault: { type: Boolean, default: false },
    codec: { type: String, default: '' },
    resolution: { type: String, default: '' },
    bitrateKbps: { type: Number, default: 0 },
    matchStatus: { type: String, enum: ['UNMATCHED', 'SUGGESTED', 'LINKED'], default: 'UNMATCHED' },
    suggestedTmdbId: { type: Number, default: null }
  },
  { timestamps: true, collection: 'movie_assets' }
);

const DeliveredVariantSchema = new Schema(
  {
    assetId: { type: String, required: true },
    qualityLabel: { type: String, default: 'HD' },
    telegramChannelId: { type: String, required: true },
    deliveredMessageId: { type: Number, required: true },
    deliveredAt: { type: Date, default: Date.now }
  },
  { _id: false }
);

const UserMovieDeliverySchema = new Schema(
  {
    userId: { type: String, required: true },
    movieId: { type: String, required: true },
    assetId: { type: String, required: true },
    telegramChannelId: { type: String, required: true },
    deliveredMessageId: { type: Number, default: null },
    deliveredVariants: { type: [DeliveredVariantSchema], default: [] },
    state: { type: String, enum: ['QUEUED', 'DELIVERING', 'DELIVERED', 'FAILED'], default: 'QUEUED' },
    attempts: { type: Number, default: 0 },
    nextAttemptAt: { type: Date, default: Date.now },
    lastError: { type: String, default: '' }
  },
  { timestamps: true, collection: 'user_movie_deliveries' }
);

const FavoriteSchema = new Schema(
  {
    userId: { type: String, required: true },
    movieId: { type: String, required: true },
    clientUpdatedAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'favorites' }
);

const WatchProgressSchema = new Schema(
  {
    userId: { type: String, required: true },
    movieId: { type: String, required: true },
    positionMs: { type: Number, default: 0 },
    durationMs: { type: Number, default: 0 },
    completed: { type: Boolean, default: false },
    clientUpdatedAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'watch_progress' }
);

const WatchSessionSchema = new Schema(
  {
    sessionId: { type: String, required: true, unique: true },
    userId: { type: String, required: true },
    movieId: { type: String, required: true },
    startedAt: { type: Date, default: Date.now },
    watchedMs: { type: Number, default: 0 },
    completed: { type: Boolean, default: false }
  },
  { timestamps: true, collection: 'watch_sessions' }
);

const UserPreferenceSchema = new Schema(
  {
    userId: { type: String, required: true, unique: true },
    favoriteGenres: { type: [String], default: [] },
    preferredLanguages: { type: [String], default: [] },
    dismissedMovieIds: { type: [String], default: [] },
    playbackQuality: { type: String, default: 'Auto quality' },
    wifiOnlyDownloads: { type: Boolean, default: false },
    notificationsEnabled: { type: Boolean, default: true },
    recommendationsConsent: { type: Boolean, default: true },
    analyticsConsent: { type: Boolean, default: false },
    appLanguage: { type: String, default: 'English' },
    clientUpdatedAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'user_preferences' }
);

const NotificationSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    userId: { type: String, required: true },
    title: { type: String, required: true },
    body: { type: String, required: true },
    kind: {
      type: String,
      enum: ['NEW_MOVIE', 'FAVORITE_UPDATE', 'TELEGRAM_ACCOUNT', 'DOWNLOAD_COMPLETE', 'RECOMMENDATION', 'ANNOUNCEMENT'],
      default: 'NEW_MOVIE'
    },
    targetMovieId: { type: String, default: '' },
    targetRoute: { type: String, default: '' },
    imageUrl: { type: String, default: '' },
    isRead: { type: Boolean, default: false }
  },
  { timestamps: true, collection: 'notifications' }
);

const AdCampaignSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    title: { type: String, required: true },
    advertiserName: { type: String, required: true },
    placement: { type: String, enum: ['BANNER_HOME', 'BANNER_DETAILS', 'VIDEO_PREROLL', 'VIDEO_MIDROLL'], required: true },
    mediaType: { type: String, enum: ['IMAGE', 'VIDEO'], required: true },
    mediaUrl: { type: String, required: true },
    clickThroughUrl: { type: String, default: '' },
    durationSeconds: { type: Number, default: 15 },
    skipAfterSeconds: { type: Number, default: 5 },
    status: { type: String, enum: ['DRAFT', 'ACTIVE', 'PAUSED', 'ENDED'], default: 'DRAFT' },
    priority: { type: Number, default: 10 },
    startAt: { type: Date, required: true },
    endAt: { type: Date, required: true }
  },
  { timestamps: true, collection: 'ad_campaigns' }
);

const AdEventSchema = new Schema(
  {
    idempotencyKey: { type: String, required: true, unique: true },
    campaignId: { type: String, required: true },
    userId: { type: String, required: true },
    movieId: { type: String, default: '' },
    sessionId: { type: String, default: '' },
    slotIndex: { type: Number, default: 0 },
    eventType: { type: String, enum: ['IMPRESSION', 'CLICK', 'SKIP', 'COMPLETE'], required: true },
    occurredAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'ad_events' }
);

const AnalyticsEventSchema = new Schema(
  {
    eventId: { type: String, required: true, unique: true },
    userId: { type: String, required: true },
    movieId: { type: String, default: '' },
    sessionId: { type: String, default: '' },
    eventType: {
      type: String,
      enum: ['MOVIE_VIEW', 'WATCH_HEARTBEAT', 'WATCH_COMPLETE', 'DOWNLOAD_START', 'DOWNLOAD_COMPLETE', 'SEARCH_QUERY', 'MOVIE_DISMISS'],
      required: true
    },
    watchedMs: { type: Number, default: 0 },
    completionPercent: { type: Number, default: 0 },
    metadata: { type: Schema.Types.Mixed, default: {} },
    occurredAt: { type: Date, default: Date.now }
  },
  { timestamps: true, collection: 'analytics_events' }
);

const AdminUserSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    email: { type: String, required: true, unique: true },
    displayName: { type: String, required: true },
    passwordHash: { type: String, required: true },
    role: { type: String, enum: ['SUPER_ADMIN', 'CONTENT_EDITOR', 'ANALYTICS_VIEWER'], default: 'SUPER_ADMIN' },
    active: { type: Boolean, default: true }
  },
  { timestamps: true, collection: 'admin_users' }
);

const AdminAuditLogSchema = new Schema(
  {
    publicId: { type: String, required: true, unique: true },
    adminId: { type: String, required: true },
    adminEmail: { type: String, required: true },
    action: { type: String, required: true },
    targetType: { type: String, required: true },
    targetId: { type: String, default: '' },
    summary: { type: String, default: '' }
  },
  { timestamps: true, collection: 'admin_audit_logs' }
);

export const Models = {
  User: mongoose.models.User || mongoose.model('User', UserSchema),
  UserDevice: mongoose.models.UserDevice || mongoose.model('UserDevice', UserDeviceSchema),
  TelegramConnection:
    mongoose.models.TelegramConnection || mongoose.model('TelegramConnection', TelegramConnectionSchema),
  TelegramChannel: mongoose.models.TelegramChannel || mongoose.model('TelegramChannel', TelegramChannelSchema),
  TelegramPairingChallenge:
    mongoose.models.TelegramPairingChallenge ||
    mongoose.model('TelegramPairingChallenge', TelegramPairingChallengeSchema),
  Movie: mongoose.models.Movie || mongoose.model('Movie', MovieSchema),
  MovieAsset: mongoose.models.MovieAsset || mongoose.model('MovieAsset', MovieAssetSchema),
  UserMovieDelivery:
    mongoose.models.UserMovieDelivery || mongoose.model('UserMovieDelivery', UserMovieDeliverySchema),
  Favorite: mongoose.models.Favorite || mongoose.model('Favorite', FavoriteSchema),
  WatchProgress: mongoose.models.WatchProgress || mongoose.model('WatchProgress', WatchProgressSchema),
  WatchSession: mongoose.models.WatchSession || mongoose.model('WatchSession', WatchSessionSchema),
  UserPreference: mongoose.models.UserPreference || mongoose.model('UserPreference', UserPreferenceSchema),
  Notification: mongoose.models.Notification || mongoose.model('Notification', NotificationSchema),
  AdCampaign: mongoose.models.AdCampaign || mongoose.model('AdCampaign', AdCampaignSchema),
  AdEvent: mongoose.models.AdEvent || mongoose.model('AdEvent', AdEventSchema),
  AnalyticsEvent: mongoose.models.AnalyticsEvent || mongoose.model('AnalyticsEvent', AnalyticsEventSchema),
  AdminUser: mongoose.models.AdminUser || mongoose.model('AdminUser', AdminUserSchema),
  AdminAuditLog: mongoose.models.AdminAuditLog || mongoose.model('AdminAuditLog', AdminAuditLogSchema)
};
