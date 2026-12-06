import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';

const EPHEMERAL_FALLBACKS = {
  access: crypto.randomBytes(32).toString('hex'),
  refresh: crypto.randomBytes(32).toString('hex'),
  admin: crypto.randomBytes(32).toString('hex'),
  envelope: crypto.randomBytes(32).toString('hex')
};

function resolveSecret(configured, kind) {
  if (configured && configured.trim().length >= 16) {
    return configured;
  }
  return EPHEMERAL_FALLBACKS[kind];
}

export function sha256Hex(value) {
  return crypto.createHash('sha256').update(String(value)).digest('hex');
}

export function randomTokenId(bytes = 24) {
  return crypto.randomBytes(bytes).toString('hex');
}

export function signUserTokens(user, deviceId, env) {
  const accessSecret = resolveSecret(env.jwtAccessSecret, 'access');
  const refreshSecret = resolveSecret(env.jwtRefreshSecret, 'refresh');

  const accessToken = jwt.sign(
    {
      sub: user.publicId,
      tgId: user.telegramUserId,
      deviceId,
      type: 'user_access'
    },
    accessSecret,
    { expiresIn: '1h', audience: 'movieorbit-user', issuer: 'movieorbit-api' }
  );

  const refreshToken = jwt.sign(
    {
      sub: user.publicId,
      deviceId,
      jti: randomTokenId(16),
      type: 'user_refresh'
    },
    refreshSecret,
    { expiresIn: '30d', audience: 'movieorbit-user', issuer: 'movieorbit-api' }
  );

  return { accessToken, refreshToken, refreshTokenHash: sha256Hex(refreshToken) };
}

export function verifyUserAccessToken(token, env) {
  const accessSecret = resolveSecret(env.jwtAccessSecret, 'access');
  return jwt.verify(token, accessSecret, {
    audience: 'movieorbit-user',
    issuer: 'movieorbit-api'
  });
}

export function verifyUserRefreshToken(token, env) {
  const refreshSecret = resolveSecret(env.jwtRefreshSecret, 'refresh');
  return jwt.verify(token, refreshSecret, {
    audience: 'movieorbit-user',
    issuer: 'movieorbit-api'
  });
}

export function signAdminToken(admin, env) {
  const adminSecret = resolveSecret(env.jwtAccessSecret, 'admin');
  return jwt.sign(
    {
      sub: admin.publicId,
      email: admin.email,
      role: admin.role,
      type: 'admin_access'
    },
    adminSecret,
    { expiresIn: '12h', audience: 'movieorbit-admin', issuer: 'movieorbit-api' }
  );
}

export function verifyAdminToken(token, env) {
  const adminSecret = resolveSecret(env.jwtAccessSecret, 'admin');
  return jwt.verify(token, adminSecret, {
    audience: 'movieorbit-admin',
    issuer: 'movieorbit-api'
  });
}

export async function hashPassword(password) {
  return bcrypt.hash(String(password), 10);
}

export async function verifyPassword(password, hash) {
  return bcrypt.compare(String(password), String(hash));
}

export function encryptEnvelope(plaintext, env) {
  const rawKey = resolveSecret(env.sessionEnvelopeKey, 'envelope');
  const key = crypto.createHash('sha256').update(rawKey).digest();
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const encrypted = Buffer.concat([cipher.update(String(plaintext), 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([iv, tag, encrypted]).toString('base64');
}

export function decryptEnvelope(encoded, env) {
  const rawKey = resolveSecret(env.sessionEnvelopeKey, 'envelope');
  const key = crypto.createHash('sha256').update(rawKey).digest();
  const raw = Buffer.from(String(encoded), 'base64');
  if (raw.length < 28) {
    throw new Error('Malformed encrypted session envelope');
  }
  const iv = raw.subarray(0, 12);
  const tag = raw.subarray(12, 28);
  const ciphertext = raw.subarray(28);
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return decrypted.toString('utf8');
}

/**
 * Official Telegram Login verification using HMAC-SHA256(data_check_string, SHA256(bot_token)).
 */
export function verifyTelegramLoginPayload(payload, botToken) {
  if (!botToken || !payload || typeof payload !== 'object' || !payload.hash || !payload.auth_date) {
    return false;
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const authDate = Number.parseInt(String(payload.auth_date), 10);
  if (Number.isNaN(authDate) || Math.abs(nowSec - authDate) > 300) {
    return false;
  }

  const checkEntries = Object.entries(payload)
    .filter(([key, value]) => key !== 'hash' && value !== undefined && value !== null && value !== '')
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([key, value]) => `${key}=${value}`);

  const checkString = checkEntries.join('\n');
  const secretKey = crypto.createHash('sha256').update(botToken).digest();
  const expectedHex = crypto.createHmac('sha256', secretKey).update(checkString).digest('hex');

  const actualBuf = Buffer.from(String(payload.hash).toLowerCase(), 'utf8');
  const expectedBuf = Buffer.from(expectedHex.toLowerCase(), 'utf8');
  if (actualBuf.length !== expectedBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(actualBuf, expectedBuf);
}

export function isSafeHttpUrl(urlString) {
  if (!urlString) return false;
  try {
    const parsed = new URL(urlString);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
      return false;
    }
    const host = parsed.hostname.toLowerCase();
    if (
      host === 'localhost' ||
      host === '127.0.0.1' ||
      host === '::1' ||
      host === '169.254.169.254' ||
      host.startsWith('10.') ||
      host.startsWith('192.168.') ||
      /^172\.(1[6-9]|2\d|3[0-1])\./.test(host)
    ) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}
