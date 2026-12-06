import crypto from 'node:crypto';

const REDACTED_KEYS = new Set([
  'authorization',
  'cookie',
  'set-cookie',
  'password',
  'token',
  'accesstoken',
  'refreshtoken',
  'bot_token',
  'telegram_bot_token',
  'telegram_api_hash',
  'api_hash',
  'session',
  'sessionstring',
  'phonecode',
  'twofactorpassword'
]);

export function redactSensitive(value) {
  if (value === null || value === undefined) return value;
  if (Array.isArray(value)) return value.map(redactSensitive);
  if (typeof value !== 'object') return value;

  const output = {};
  for (const [key, val] of Object.entries(value)) {
    if (REDACTED_KEYS.has(key.toLowerCase())) {
      output[key] = '[REDACTED]';
    } else if (typeof val === 'object' && val !== null) {
      output[key] = redactSensitive(val);
    } else {
      output[key] = val;
    }
  }
  return output;
}

export function logInfo(message, meta = {}) {
  console.log(
    JSON.stringify({
      level: 'info',
      ts: new Date().toISOString(),
      message,
      ...redactSensitive(meta)
    })
  );
}

export function logWarn(message, meta = {}) {
  console.warn(
    JSON.stringify({
      level: 'warn',
      ts: new Date().toISOString(),
      message,
      ...redactSensitive(meta)
    })
  );
}

export function logError(message, meta = {}) {
  console.error(
    JSON.stringify({
      level: 'error',
      ts: new Date().toISOString(),
      message,
      ...redactSensitive(meta)
    })
  );
}

export function requestLoggerMiddleware(req, res, next) {
  const requestId = req.headers['x-request-id'] || crypto.randomUUID();
  req.requestId = String(requestId);
  res.setHeader('X-Request-Id', req.requestId);

  const startedAt = Date.now();
  res.on('finish', () => {
    logInfo('http_request', {
      requestId: req.requestId,
      method: req.method,
      path: req.originalUrl || req.url,
      statusCode: res.statusCode,
      durationMs: Date.now() - startedAt
    });
  });

  next();
}
