import mongoose from 'mongoose';
import { ApiError } from '../middleware/errorHandler.js';
import { Models } from '../models/schemas.js';
import { randomTokenId } from '../security/tokens.js';
import { sortAssetsByQuality } from '../utils/videoQuality.js';

function assertMongoReady() {
  if (mongoose.connection.readyState !== 1) {
    throw new ApiError(503, 'DATABASE_UNAVAILABLE', 'MongoDB connection is not configured or unavailable.');
  }
}

function toPlain(doc) {
  if (!doc) return null;
  if (typeof doc.toObject === 'function') {
    return doc.toObject();
  }
  return { ...doc };
}

export function createMongoStore() {
  return {
    async findUserByPublicId(publicId) {
      assertMongoReady();
      return toPlain(await Models.User.findOne({ publicId }));
    },
    async findUserByTelegramId(telegramUserId) {
      assertMongoReady();
      return toPlain(await Models.User.findOne({ telegramUserId: String(telegramUserId) }));
    },
    async upsertTelegramUser({ telegramUserId, displayName, username, avatarUrl }) {
      assertMongoReady();
      const existing = await Models.User.findOne({ telegramUserId: String(telegramUserId) });
      if (existing) {
        existing.displayName = displayName || existing.displayName;
        existing.username = username ?? existing.username;
        existing.avatarUrl = avatarUrl ?? existing.avatarUrl;
        existing.accountStatus = 'ACTIVE';
        existing.lastActiveAt = new Date();
        await existing.save();
        return toPlain(existing);
      }
      const created = await Models.User.create({
        publicId: `usr_${randomTokenId(10)}`,
        telegramUserId: String(telegramUserId),
        displayName: displayName || 'MovieOrbit Viewer',
        username: username || '',
        avatarUrl: avatarUrl || ''
      });
      return toPlain(created);
    },
    async upsertDevice({ userId, deviceId, platform, appVersion, fcmToken, refreshTokenHash }) {
      assertMongoReady();
      const update = { lastSeenAt: new Date() };
      if (platform !== undefined) update.platform = platform;
      if (appVersion !== undefined) update.appVersion = appVersion;
      if (fcmToken !== undefined) update.fcmToken = fcmToken;
      if (refreshTokenHash !== undefined) update.refreshTokenHash = refreshTokenHash;
      const doc = await Models.UserDevice.findOneAndUpdate(
        { userId, deviceId },
        { $set: update, $setOnInsert: { userId, deviceId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async findDevice(userId, deviceId) {
      assertMongoReady();
      return toPlain(await Models.UserDevice.findOne({ userId, deviceId }));
    },
    async revokeDevice(userId, deviceId) {
      assertMongoReady();
      await Models.UserDevice.updateOne({ userId, deviceId }, { $set: { refreshTokenHash: '' } });
    },
    async listUserDevices(userId) {
      assertMongoReady();
      const list = await Models.UserDevice.find({ userId });
      return list.map(toPlain);
    },
    async listAllUserDevices() {
      assertMongoReady();
      return (await Models.UserDevice.find({})).map(toPlain);
    },
    async deleteUserAccount(userId) {
      assertMongoReady();
      await Promise.all([
        Models.UserDevice.deleteMany({ userId }),
        Models.TelegramConnection.deleteMany({ userId }),
        Models.TelegramChannel.deleteMany({ userId }),
        Models.TelegramPairingChallenge.deleteMany({ userId }),
        Models.UserMovieDelivery.deleteMany({ userId }),
        Models.Favorite.deleteMany({ userId }),
        Models.WatchProgress.deleteMany({ userId }),
        Models.UserPreference.deleteMany({ userId }),
        Models.Notification.deleteMany({ userId }),
        Models.User.deleteOne({ publicId: userId })
      ]);
    },
    async getTelegramChannel(userId) {
      assertMongoReady();
      return toPlain(await Models.TelegramChannel.findOne({ userId }));
    },
    async upsertTelegramChannel(userId, patch) {
      assertMongoReady();
      const doc = await Models.TelegramChannel.findOneAndUpdate(
        { userId },
        { $set: patch, $setOnInsert: { userId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async upsertTelegramConnection(userId, patch) {
      assertMongoReady();
      const doc = await Models.TelegramConnection.findOneAndUpdate(
        { userId },
        { $set: patch, $setOnInsert: { userId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async getTelegramConnection(userId) {
      assertMongoReady();
      return toPlain(await Models.TelegramConnection.findOne({ userId }));
    },
    async createPairingChallenge(challenge) {
      assertMongoReady();
      return toPlain(await Models.TelegramPairingChallenge.create(challenge));
    },
    async findPairingChallengeByNonceHash(nonceHash) {
      assertMongoReady();
      return toPlain(await Models.TelegramPairingChallenge.findOne({ nonceHash }));
    },
    async updatePairingChallenge(nonceHash, patch) {
      assertMongoReady();
      return toPlain(
        await Models.TelegramPairingChallenge.findOneAndUpdate({ nonceHash }, { $set: patch }, { new: true })
      );
    },
    async consumeConfirmedChallenge(nonceHash, expectedDeviceId = '', expectedClaimCodeHash = '') {
      assertMongoReady();
      const filter = { nonceHash, status: 'CONFIRMED' };
      if (expectedDeviceId) filter.deviceId = expectedDeviceId;
      if (expectedClaimCodeHash) filter.claimCodeHash = expectedClaimCodeHash;
      return toPlain(
        await Models.TelegramPairingChallenge.findOneAndUpdate(
          filter,
          { $set: { status: 'CONSUMED' } },
          { new: true }
        )
      );
    },
    async listMovies({ status, genre, year, minRating, query } = {}) {
      assertMongoReady();
      const filter = {};
      if (status) filter.status = status;
      if (genre && genre !== 'All') filter.genres = genre;
      if (year && year !== 'Any year') {
        if (year === '2020–2023') {
          filter.releaseYear = { $gte: 2020, $lte: 2023 };
        } else {
          const parsedYear = Number.parseInt(year, 10);
          if (!Number.isNaN(parsedYear)) filter.releaseYear = parsedYear;
        }
      }
      if (minRating !== undefined && minRating !== null) {
        filter.rating = { $gte: Number(minRating) };
      }
      let docs = await Models.Movie.find(filter).sort({ releaseYear: -1, popularity: -1 });
      let list = docs.map(toPlain);
      if (query && query.trim()) {
        const q = query.trim().toLowerCase();
        list = list.filter(
          (m) =>
            m.title.toLowerCase().includes(q) ||
            (m.originalTitle || '').toLowerCase().includes(q) ||
            (m.genres || []).some((g) => g.toLowerCase().includes(q)) ||
            (m.cast || []).some((c) => (c.name || '').toLowerCase().includes(q))
        );
      }
      return list;
    },
    async findMovieById(publicId) {
      assertMongoReady();
      return toPlain(await Models.Movie.findOne({ publicId }));
    },
    async upsertMovie(movie) {
      assertMongoReady();
      const publicId = movie.publicId || `mov_${randomTokenId(8)}`;
      const doc = await Models.Movie.findOneAndUpdate(
        { publicId },
        { $set: { ...movie, publicId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async deleteMovie(publicId) {
      assertMongoReady();
      const res = await Models.Movie.deleteOne({ publicId });
      await Models.MovieAsset.updateMany({ movieId: publicId }, { $set: { movieId: '', matchStatus: 'UNMATCHED' } });
      await Models.Favorite.deleteMany({ movieId: publicId });
      await Models.UserMovieDelivery.deleteMany({ movieId: publicId });
      return res.deletedCount > 0;
    },
    async createOrFindMovieAsset(asset) {
      assertMongoReady();
      const existing = await Models.MovieAsset.findOne({
        sourceChatId: asset.sourceChatId,
        sourceMessageId: asset.sourceMessageId
      });
      if (existing) return toPlain(existing);
      const created = await Models.MovieAsset.create({
        publicId: `ast_${randomTokenId(8)}`,
        ...asset
      });
      return toPlain(created);
    },
    async listMovieAssets(filter = {}) {
      assertMongoReady();
      return (await Models.MovieAsset.find(filter).sort({ createdAt: -1 })).map(toPlain);
    },
    async updateMovieAsset(publicId, patch) {
      assertMongoReady();
      return toPlain(await Models.MovieAsset.findOneAndUpdate({ publicId }, { $set: patch }, { new: true }));
    },
    async deleteMovieAsset(publicId) {
      assertMongoReady();
      const res = await Models.MovieAsset.deleteOne({ publicId });
      return res.deletedCount > 0;
    },
    async findAssetById(publicId) {
      assertMongoReady();
      return toPlain(await Models.MovieAsset.findOne({ publicId }));
    },
    async findAssetsForMovie(movieId) {
      assertMongoReady();
      const rows = (await Models.MovieAsset.find({ movieId })).map(toPlain);
      return sortAssetsByQuality(rows);
    },
    async findAssetForMovie(movieId) {
      assertMongoReady();
      const rows = (await Models.MovieAsset.find({ movieId })).map(toPlain);
      return sortAssetsByQuality(rows)[0] || null;
    },
    async setDefaultMovieAsset(movieId, assetId) {
      assertMongoReady();
      await Models.MovieAsset.updateMany({ movieId }, { $set: { isDefault: false } });
      return toPlain(
        await Models.MovieAsset.findOneAndUpdate(
          { publicId: assetId, movieId },
          { $set: { isDefault: true, matchStatus: 'LINKED' } },
          { new: true }
        )
      );
    },
    async unlinkMovieAsset(publicId) {
      assertMongoReady();
      return toPlain(
        await Models.MovieAsset.findOneAndUpdate(
          { publicId },
          { $set: { movieId: '', matchStatus: 'UNMATCHED', isDefault: false } },
          { new: true }
        )
      );
    },
    async listUserDeliveries(userId) {
      assertMongoReady();
      return (await Models.UserMovieDelivery.find({ userId })).map(toPlain);
    },
    async listAllDeliveries(filter = {}) {
      assertMongoReady();
      return (await Models.UserMovieDelivery.find(filter).sort({ updatedAt: -1 }).limit(200)).map(toPlain);
    },
    async findDelivery(userId, movieId) {
      assertMongoReady();
      return toPlain(await Models.UserMovieDelivery.findOne({ userId, movieId }));
    },
    async upsertDelivery({ userId, movieId, ...patch }) {
      assertMongoReady();
      const doc = await Models.UserMovieDelivery.findOneAndUpdate(
        { userId, movieId },
        { $set: patch, $setOnInsert: { userId, movieId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async retryFailedDeliveries() {
      assertMongoReady();
      const res = await Models.UserMovieDelivery.updateMany(
        { state: 'FAILED' },
        { $set: { state: 'QUEUED', lastError: '', nextAttemptAt: new Date() } }
      );
      return res.modifiedCount || 0;
    },
    async listFavorites(userId) {
      assertMongoReady();
      return (await Models.Favorite.find({ userId }).sort({ createdAt: -1 })).map(toPlain);
    },
    async listAllFavorites() {
      assertMongoReady();
      return (await Models.Favorite.find({})).map(toPlain);
    },
    async addFavorite(userId, movieId) {
      assertMongoReady();
      const doc = await Models.Favorite.findOneAndUpdate(
        { userId, movieId },
        { $set: { clientUpdatedAt: new Date() }, $setOnInsert: { userId, movieId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async removeFavorite(userId, movieId) {
      assertMongoReady();
      await Models.Favorite.deleteOne({ userId, movieId });
    },
    async listWatchProgress(userId) {
      assertMongoReady();
      return (await Models.WatchProgress.find({ userId }).sort({ updatedAt: -1 })).map(toPlain);
    },
    async listAllWatchProgress() {
      assertMongoReady();
      return (await Models.WatchProgress.find({})).map(toPlain);
    },
    async upsertWatchProgressLww(userId, movieId, { positionMs, durationMs, completed, clientUpdatedAt }) {
      assertMongoReady();
      const incomingDate = clientUpdatedAt ? new Date(clientUpdatedAt) : new Date();
      const existing = await Models.WatchProgress.findOne({ userId, movieId });
      if (existing && existing.clientUpdatedAt && existing.clientUpdatedAt > incomingDate) {
        return { record: toPlain(existing), accepted: false };
      }
      const doc = await Models.WatchProgress.findOneAndUpdate(
        { userId, movieId },
        {
          $set: { positionMs, durationMs, completed: Boolean(completed), clientUpdatedAt: incomingDate },
          $setOnInsert: { userId, movieId }
        },
        { upsert: true, new: true }
      );
      return { record: toPlain(doc), accepted: true };
    },
    async clearWatchProgress(userId) {
      assertMongoReady();
      await Models.WatchProgress.deleteMany({ userId });
    },
    async getPreferences(userId) {
      assertMongoReady();
      const existing = await Models.UserPreference.findOne({ userId });
      return existing ? toPlain(existing) : { userId, favoriteGenres: [], preferredLanguages: [], dismissedMovieIds: [], playbackQuality: 'Auto quality', wifiOnlyDownloads: false, notificationsEnabled: true, recommendationsConsent: true, analyticsConsent: false, appLanguage: 'English' };
    },
    async listAllUserPreferences() {
      assertMongoReady();
      return (await Models.UserPreference.find({})).map(toPlain);
    },
    async upsertPreferencesLww(userId, patch) {
      assertMongoReady();
      const incomingDate = patch.clientUpdatedAt ? new Date(patch.clientUpdatedAt) : new Date();
      const existing = await Models.UserPreference.findOne({ userId });
      if (existing && existing.clientUpdatedAt && existing.clientUpdatedAt > incomingDate) {
        return toPlain(existing);
      }
      const doc = await Models.UserPreference.findOneAndUpdate(
        { userId },
        { $set: { ...patch, clientUpdatedAt: incomingDate }, $setOnInsert: { userId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async listNotifications(userId) {
      assertMongoReady();
      return (await Models.Notification.find({ userId }).sort({ createdAt: -1 }).limit(100)).map(toPlain);
    },
    async listNotificationHistory({ limit = 100, kind } = {}) {
      assertMongoReady();
      const filter = {};
      if (kind && kind !== 'ALL') filter.kind = kind;
      return (await Models.Notification.find(filter).sort({ createdAt: -1 }).limit(Math.min(500, limit))).map(toPlain);
    },
    async createNotification(notif) {
      assertMongoReady();
      return toPlain(
        await Models.Notification.create({ publicId: `ntf_${randomTokenId(8)}`, ...notif })
      );
    },
    async markNotificationRead(userId, publicId) {
      assertMongoReady();
      await Models.Notification.updateOne({ userId, publicId }, { $set: { isRead: true } });
    },
    async markAllNotificationsRead(userId) {
      assertMongoReady();
      await Models.Notification.updateMany({ userId }, { $set: { isRead: true } });
    },
    async listUsers() {
      assertMongoReady();
      return (await Models.User.find({}).sort({ createdAt: -1 }).limit(200)).map(toPlain);
    },
    async updateUserStatus(publicId, accountStatus) {
      assertMongoReady();
      return toPlain(
        await Models.User.findOneAndUpdate({ publicId }, { $set: { accountStatus } }, { new: true })
      );
    },
    async listTelegramChannels() {
      assertMongoReady();
      return (await Models.TelegramChannel.find({})).map(toPlain);
    },
    async listConnectedChannelUsers() {
      assertMongoReady();
      return (await Models.TelegramChannel.find({ status: 'CONNECTED' })).map(toPlain);
    },
    async listAdCampaigns(filter = {}) {
      assertMongoReady();
      return (await Models.AdCampaign.find(filter).sort({ priority: -1, createdAt: -1 })).map(toPlain);
    },
    async upsertAdCampaign(campaign) {
      assertMongoReady();
      const publicId = campaign.publicId || `adc_${randomTokenId(8)}`;
      const doc = await Models.AdCampaign.findOneAndUpdate(
        { publicId },
        { $set: { ...campaign, publicId } },
        { upsert: true, new: true }
      );
      return toPlain(doc);
    },
    async deleteAdCampaign(publicId) {
      assertMongoReady();
      const res = await Models.AdCampaign.deleteOne({ publicId });
      return res.deletedCount > 0;
    },
    async recordAdEventIdempotent(event) {
      assertMongoReady();
      try {
        const doc = await Models.AdEvent.create(event);
        return { inserted: true, event: toPlain(doc) };
      } catch (err) {
        if (err && err.code === 11000) {
          return { inserted: false };
        }
        throw err;
      }
    },
    async listAdEvents(filter = {}) {
      assertMongoReady();
      return (await Models.AdEvent.find(filter).sort({ occurredAt: -1 }).limit(5000)).map(toPlain);
    },
    async recordAnalyticsEventIdempotent(event) {
      assertMongoReady();
      try {
        const doc = await Models.AnalyticsEvent.create(event);
        return { inserted: true, event: toPlain(doc) };
      } catch (err) {
        if (err && err.code === 11000) {
          return { inserted: false };
        }
        throw err;
      }
    },
    async listAnalyticsEvents(filter = {}) {
      assertMongoReady();
      return (await Models.AnalyticsEvent.find(filter).sort({ occurredAt: -1 }).limit(5000)).map(toPlain);
    },
    async countAdmins() {
      assertMongoReady();
      return Models.AdminUser.countDocuments();
    },
    async findAdminByEmail(email) {
      assertMongoReady();
      return toPlain(await Models.AdminUser.findOne({ email: String(email).toLowerCase() }));
    },
    async findAdminByPublicId(publicId) {
      assertMongoReady();
      return toPlain(await Models.AdminUser.findOne({ publicId }));
    },
    async createAdmin(admin) {
      assertMongoReady();
      return toPlain(
        await Models.AdminUser.create({
          publicId: `adm_${randomTokenId(8)}`,
          ...admin,
          email: String(admin.email).toLowerCase()
        })
      );
    },
    async createAuditLog(entry) {
      assertMongoReady();
      return toPlain(
        await Models.AdminAuditLog.create({ publicId: `aud_${randomTokenId(8)}`, ...entry })
      );
    },
    async listAuditLogs() {
      assertMongoReady();
      return (await Models.AdminAuditLog.find({}).sort({ createdAt: -1 }).limit(200)).map(toPlain);
    }
  };
}

/**
 * Isolated in-memory store used strictly by automated `node --test` suites when no external
 * MongoDB daemon is running in CI. Never used as a fallback in production.
 */
export function createMemoryStore() {
  const state = {
    users: [],
    devices: [],
    tgConnections: [],
    tgChannels: [],
    pairingChallenges: [],
    movies: [],
    assets: [],
    deliveries: [],
    favorites: [],
    progress: [],
    preferences: [],
    notifications: [],
    adCampaigns: [],
    adEvents: [],
    analyticsEvents: [],
    admins: [],
    auditLogs: []
  };

  return {
    _state: state,
    async findUserByPublicId(publicId) {
      return state.users.find((u) => u.publicId === publicId) || null;
    },
    async findUserByTelegramId(telegramUserId) {
      return state.users.find((u) => u.telegramUserId === String(telegramUserId)) || null;
    },
    async upsertTelegramUser({ telegramUserId, displayName, username, avatarUrl }) {
      let user = state.users.find((u) => u.telegramUserId === String(telegramUserId));
      if (user) {
        user.displayName = displayName || user.displayName;
        user.username = username ?? user.username;
        user.avatarUrl = avatarUrl ?? user.avatarUrl;
        user.accountStatus = 'ACTIVE';
        user.lastActiveAt = new Date();
        return { ...user };
      }
      user = {
        publicId: `usr_${randomTokenId(8)}`,
        telegramUserId: String(telegramUserId),
        displayName: displayName || 'MovieOrbit Viewer',
        username: username || '',
        avatarUrl: avatarUrl || '',
        accountStatus: 'ACTIVE',
        createdAt: new Date(),
        lastActiveAt: new Date()
      };
      state.users.push(user);
      return { ...user };
    },
    async upsertDevice({ userId, deviceId, platform, appVersion, fcmToken, refreshTokenHash }) {
      let dev = state.devices.find((d) => d.userId === userId && d.deviceId === deviceId);
      if (!dev) {
        dev = { userId, deviceId, platform: platform || 'android', appVersion: appVersion || '1.0.0', fcmToken: '', refreshTokenHash: '' };
        state.devices.push(dev);
      }
      if (platform !== undefined) dev.platform = platform;
      if (appVersion !== undefined) dev.appVersion = appVersion;
      if (fcmToken !== undefined) dev.fcmToken = fcmToken;
      if (refreshTokenHash !== undefined) dev.refreshTokenHash = refreshTokenHash;
      dev.lastSeenAt = new Date();
      return { ...dev };
    },
    async findDevice(userId, deviceId) {
      return state.devices.find((d) => d.userId === userId && d.deviceId === deviceId) || null;
    },
    async revokeDevice(userId, deviceId) {
      const dev = state.devices.find((d) => d.userId === userId && d.deviceId === deviceId);
      if (dev) dev.refreshTokenHash = '';
    },
    async listUserDevices(userId) {
      return state.devices.filter((d) => d.userId === userId).map((d) => ({ ...d }));
    },
    async listAllUserDevices() {
      return state.devices.map((d) => ({ ...d }));
    },
    async deleteUserAccount(userId) {
      state.devices = state.devices.filter((d) => d.userId !== userId);
      state.tgConnections = state.tgConnections.filter((c) => c.userId !== userId);
      state.tgChannels = state.tgChannels.filter((c) => c.userId !== userId);
      state.pairingChallenges = state.pairingChallenges.filter((c) => c.userId !== userId);
      state.deliveries = state.deliveries.filter((d) => d.userId !== userId);
      state.favorites = state.favorites.filter((f) => f.userId !== userId);
      state.progress = state.progress.filter((p) => p.userId !== userId);
      state.preferences = state.preferences.filter((p) => p.userId !== userId);
      state.notifications = state.notifications.filter((n) => n.userId !== userId);
      state.users = state.users.filter((u) => u.publicId !== userId);
    },
    async getTelegramChannel(userId) {
      return state.tgChannels.find((c) => c.userId === userId) || null;
    },
    async upsertTelegramChannel(userId, patch) {
      let ch = state.tgChannels.find((c) => c.userId === userId);
      if (!ch) {
        ch = { userId, channelTitle: 'MovieOrbit — My Movies', status: 'NOT_CREATED', botPermissionsVerified: false };
        state.tgChannels.push(ch);
      }
      Object.assign(ch, patch, { updatedAt: new Date() });
      return { ...ch };
    },
    async upsertTelegramConnection(userId, patch) {
      let conn = state.tgConnections.find((c) => c.userId === userId);
      if (!conn) {
        conn = { userId, status: 'CONNECTED', encryptedSessionEnvelope: '' };
        state.tgConnections.push(conn);
      }
      Object.assign(conn, patch, { updatedAt: new Date() });
      return { ...conn };
    },
    async getTelegramConnection(userId) {
      return state.tgConnections.find((c) => c.userId === userId) || null;
    },
    async createPairingChallenge(challenge) {
      const entry = { ...challenge, createdAt: new Date() };
      state.pairingChallenges.push(entry);
      return { ...entry };
    },
    async findPairingChallengeByNonceHash(nonceHash) {
      return state.pairingChallenges.find((c) => c.nonceHash === nonceHash) || null;
    },
    async updatePairingChallenge(nonceHash, patch) {
      const found = state.pairingChallenges.find((c) => c.nonceHash === nonceHash);
      if (!found) return null;
      Object.assign(found, patch);
      return { ...found };
    },
    async consumeConfirmedChallenge(nonceHash, expectedDeviceId = '', expectedClaimCodeHash = '') {
      const found = state.pairingChallenges.find((c) => c.nonceHash === nonceHash);
      if (!found || found.status !== 'CONFIRMED') return null;
      if (expectedDeviceId && found.deviceId !== expectedDeviceId) return null;
      if (expectedClaimCodeHash && found.claimCodeHash !== expectedClaimCodeHash) return null;
      found.status = 'CONSUMED';
      return { ...found };
    },
    async listMovies({ status, genre, year, minRating, query } = {}) {
      let list = [...state.movies];
      if (status) list = list.filter((m) => m.status === status);
      if (genre && genre !== 'All') list = list.filter((m) => (m.genres || []).includes(genre));
      if (year && year !== 'Any year') {
        if (year === '2020–2023') list = list.filter((m) => m.releaseYear >= 2020 && m.releaseYear <= 2023);
        else list = list.filter((m) => String(m.releaseYear) === String(year));
      }
      if (minRating !== undefined && minRating !== null) list = list.filter((m) => (m.rating || 0) >= Number(minRating));
      if (query && query.trim()) {
        const q = query.trim().toLowerCase();
        list = list.filter(
          (m) =>
            m.title.toLowerCase().includes(q) ||
            (m.genres || []).some((g) => g.toLowerCase().includes(q)) ||
            (m.cast || []).some((c) => (c.name || '').toLowerCase().includes(q))
        );
      }
      return list;
    },
    async findMovieById(publicId) {
      return state.movies.find((m) => m.publicId === publicId) || null;
    },
    async upsertMovie(movie) {
      const publicId = movie.publicId || `mov_${randomTokenId(8)}`;
      const existing = state.movies.find((m) => m.publicId === publicId);
      if (existing) {
        Object.assign(existing, movie, { publicId, updatedAt: new Date() });
        return { ...existing };
      }
      const created = { genres: [], cast: [], status: 'DRAFT', rating: 0, popularity: 0, ...movie, publicId, createdAt: new Date(), updatedAt: new Date() };
      state.movies.push(created);
      return { ...created };
    },
    async deleteMovie(publicId) {
      const before = state.movies.length;
      state.movies = state.movies.filter((m) => m.publicId !== publicId);
      state.assets.forEach((a) => {
        if (a.movieId === publicId) {
          a.movieId = '';
          a.matchStatus = 'UNMATCHED';
        }
      });
      state.favorites = state.favorites.filter((f) => f.movieId !== publicId);
      state.deliveries = state.deliveries.filter((d) => d.movieId !== publicId);
      return state.movies.length < before;
    },
    async createOrFindMovieAsset(asset) {
      const existing = state.assets.find(
        (a) => a.sourceChatId === asset.sourceChatId && a.sourceMessageId === asset.sourceMessageId
      );
      if (existing) return { ...existing };
      const created = { publicId: `ast_${randomTokenId(8)}`, matchStatus: 'UNMATCHED', ...asset, createdAt: new Date() };
      state.assets.push(created);
      return { ...created };
    },
    async listMovieAssets(filter = {}) {
      return state.assets.filter((a) => !filter.matchStatus || a.matchStatus === filter.matchStatus);
    },
    async updateMovieAsset(publicId, patch) {
      const found = state.assets.find((a) => a.publicId === publicId);
      if (!found) return null;
      Object.assign(found, patch);
      return { ...found };
    },
    async deleteMovieAsset(publicId) {
      const before = state.assets.length;
      state.assets = state.assets.filter((a) => a.publicId !== publicId);
      return state.assets.length < before;
    },
    async findAssetById(publicId) {
      const found = state.assets.find((a) => a.publicId === publicId);
      return found ? { ...found } : null;
    },
    async findAssetsForMovie(movieId) {
      return sortAssetsByQuality(state.assets.filter((a) => a.movieId === movieId).map((a) => ({ ...a })));
    },
    async findAssetForMovie(movieId) {
      const rows = sortAssetsByQuality(state.assets.filter((a) => a.movieId === movieId));
      return rows[0] ? { ...rows[0] } : null;
    },
    async setDefaultMovieAsset(movieId, assetId) {
      let target = null;
      state.assets.forEach((a) => {
        if (a.movieId === movieId) {
          a.isDefault = a.publicId === assetId;
          if (a.isDefault) {
            a.matchStatus = 'LINKED';
            target = { ...a };
          }
        }
      });
      return target;
    },
    async unlinkMovieAsset(publicId) {
      const found = state.assets.find((a) => a.publicId === publicId);
      if (!found) return null;
      found.movieId = '';
      found.matchStatus = 'UNMATCHED';
      found.isDefault = false;
      return { ...found };
    },
    async listUserDeliveries(userId) {
      return state.deliveries.filter((d) => d.userId === userId);
    },
    async listAllDeliveries(filter = {}) {
      return state.deliveries.filter((d) => !filter.state || d.state === filter.state);
    },
    async findDelivery(userId, movieId) {
      return state.deliveries.find((d) => d.userId === userId && d.movieId === movieId) || null;
    },
    async upsertDelivery({ userId, movieId, ...patch }) {
      let item = state.deliveries.find((d) => d.userId === userId && d.movieId === movieId);
      if (!item) {
        item = { userId, movieId, state: 'QUEUED', attempts: 0 };
        state.deliveries.push(item);
      }
      Object.assign(item, patch, { updatedAt: new Date() });
      return { ...item };
    },
    async retryFailedDeliveries() {
      let count = 0;
      state.deliveries.forEach((d) => {
        if (d.state === 'FAILED') {
          d.state = 'QUEUED';
          d.lastError = '';
          d.nextAttemptAt = new Date();
          count += 1;
        }
      });
      return count;
    },
    async listFavorites(userId) {
      return state.favorites.filter((f) => f.userId === userId);
    },
    async listAllFavorites() {
      return [...state.favorites];
    },
    async addFavorite(userId, movieId) {
      let fav = state.favorites.find((f) => f.userId === userId && f.movieId === movieId);
      if (!fav) {
        fav = { userId, movieId, createdAt: new Date(), clientUpdatedAt: new Date() };
        state.favorites.push(fav);
      }
      return { ...fav };
    },
    async removeFavorite(userId, movieId) {
      state.favorites = state.favorites.filter((f) => !(f.userId === userId && f.movieId === movieId));
    },
    async listWatchProgress(userId) {
      return state.progress.filter((p) => p.userId === userId);
    },
    async listAllWatchProgress() {
      return [...state.progress];
    },
    async upsertWatchProgressLww(userId, movieId, { positionMs, durationMs, completed, clientUpdatedAt }) {
      const incomingDate = clientUpdatedAt ? new Date(clientUpdatedAt) : new Date();
      let existing = state.progress.find((p) => p.userId === userId && p.movieId === movieId);
      if (existing && existing.clientUpdatedAt && existing.clientUpdatedAt > incomingDate) {
        return { record: { ...existing }, accepted: false };
      }
      if (!existing) {
        existing = { userId, movieId, positionMs, durationMs, completed: Boolean(completed), clientUpdatedAt: incomingDate, updatedAt: new Date() };
        state.progress.push(existing);
      } else {
        Object.assign(existing, { positionMs, durationMs, completed: Boolean(completed), clientUpdatedAt: incomingDate, updatedAt: new Date() });
      }
      return { record: { ...existing }, accepted: true };
    },
    async clearWatchProgress(userId) {
      state.progress = state.progress.filter((p) => p.userId !== userId);
    },
    async getPreferences(userId) {
      return (
        state.preferences.find((p) => p.userId === userId) || {
          userId,
          favoriteGenres: [],
          preferredLanguages: [],
          dismissedMovieIds: [],
          playbackQuality: 'Auto quality',
          wifiOnlyDownloads: false,
          notificationsEnabled: true,
          recommendationsConsent: true,
          analyticsConsent: false,
          appLanguage: 'English'
        }
      );
    },
    async listAllUserPreferences() {
      return [...state.preferences];
    },
    async upsertPreferencesLww(userId, patch) {
      const incomingDate = patch.clientUpdatedAt ? new Date(patch.clientUpdatedAt) : new Date();
      let pref = state.preferences.find((p) => p.userId === userId);
      if (pref && pref.clientUpdatedAt && pref.clientUpdatedAt > incomingDate) {
        return { ...pref };
      }
      if (!pref) {
        pref = { userId, favoriteGenres: [], preferredLanguages: [], dismissedMovieIds: [], ...patch, clientUpdatedAt: incomingDate };
        state.preferences.push(pref);
      } else {
        Object.assign(pref, patch, { clientUpdatedAt: incomingDate });
      }
      return { ...pref };
    },
    async listNotifications(userId) {
      return state.notifications.filter((n) => n.userId === userId).sort((a, b) => b.createdAt - a.createdAt);
    },
    async listNotificationHistory({ limit = 100, kind } = {}) {
      return state.notifications
        .filter((n) => !kind || kind === 'ALL' || n.kind === kind)
        .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
        .slice(0, Math.min(500, limit));
    },
    async createNotification(notif) {
      const item = { publicId: `ntf_${randomTokenId(8)}`, isRead: false, createdAt: new Date(), ...notif };
      state.notifications.push(item);
      return { ...item };
    },
    async markNotificationRead(userId, publicId) {
      const item = state.notifications.find((n) => n.userId === userId && n.publicId === publicId);
      if (item) item.isRead = true;
    },
    async markAllNotificationsRead(userId) {
      state.notifications.filter((n) => n.userId === userId).forEach((n) => { n.isRead = true; });
    },
    async listUsers() {
      return [...state.users];
    },
    async updateUserStatus(publicId, accountStatus) {
      const user = state.users.find((u) => u.publicId === publicId);
      if (!user) return null;
      user.accountStatus = accountStatus;
      return { ...user };
    },
    async listTelegramChannels() {
      return [...state.tgChannels];
    },
    async listConnectedChannelUsers() {
      return state.tgChannels.filter((c) => c.status === 'CONNECTED');
    },
    async listAdCampaigns(filter = {}) {
      return state.adCampaigns.filter((c) => !filter.status || c.status === filter.status);
    },
    async upsertAdCampaign(campaign) {
      const publicId = campaign.publicId || `adc_${randomTokenId(8)}`;
      const existing = state.adCampaigns.find((c) => c.publicId === publicId);
      if (existing) {
        Object.assign(existing, campaign, { publicId });
        return { ...existing };
      }
      const created = { ...campaign, publicId, createdAt: new Date() };
      state.adCampaigns.push(created);
      return { ...created };
    },
    async deleteAdCampaign(publicId) {
      const before = state.adCampaigns.length;
      state.adCampaigns = state.adCampaigns.filter((c) => c.publicId !== publicId);
      return state.adCampaigns.length < before;
    },
    async recordAdEventIdempotent(event) {
      if (state.adEvents.some((e) => e.idempotencyKey === event.idempotencyKey)) {
        return { inserted: false };
      }
      const created = { occurredAt: new Date(), ...event };
      state.adEvents.push(created);
      return { inserted: true, event: created };
    },
    async listAdEvents(filter = {}) {
      return state.adEvents.filter((e) => !filter.campaignId || e.campaignId === filter.campaignId);
    },
    async recordAnalyticsEventIdempotent(event) {
      if (state.analyticsEvents.some((e) => e.eventId === event.eventId)) {
        return { inserted: false };
      }
      const created = { occurredAt: new Date(), ...event };
      state.analyticsEvents.push(created);
      return { inserted: true, event: created };
    },
    async listAnalyticsEvents(filter = {}) {
      return state.analyticsEvents.filter((e) => !filter.movieId || e.movieId === filter.movieId);
    },
    async countAdmins() {
      return state.admins.length;
    },
    async findAdminByEmail(email) {
      return state.admins.find((a) => a.email === String(email).toLowerCase()) || null;
    },
    async findAdminByPublicId(publicId) {
      return state.admins.find((a) => a.publicId === publicId) || null;
    },
    async createAdmin(admin) {
      const created = {
        publicId: `adm_${randomTokenId(8)}`,
        active: true,
        ...admin,
        email: String(admin.email).toLowerCase(),
        createdAt: new Date()
      };
      state.admins.push(created);
      return { ...created };
    },
    async createAuditLog(entry) {
      const log = { publicId: `aud_${randomTokenId(8)}`, createdAt: new Date(), ...entry };
      state.auditLogs.push(log);
      return { ...log };
    },
    async listAuditLogs() {
      return [...state.auditLogs].reverse();
    }
  };
}
