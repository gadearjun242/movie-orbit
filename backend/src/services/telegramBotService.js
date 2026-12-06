import crypto from 'node:crypto';
import { ApiError } from '../middleware/errorHandler.js';

export function verifyWebhookSecretHeader(providedSecret, expectedSecret) {
  if (!providedSecret || !expectedSecret) return false;
  const a = Buffer.from(String(providedSecret), 'utf8');
  const b = Buffer.from(String(expectedSecret), 'utf8');
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

export async function callTelegramBotApi(method, payload, env, fetchImpl = fetch) {
  if (!env.telegramBotToken) {
    throw new ApiError(503, 'TELEGRAM_BOT_NOT_CONFIGURED', 'TELEGRAM_BOT_TOKEN is not configured.');
  }
  const url = `https://api.telegram.org/bot${env.telegramBotToken}/${method}`;
  const response = await fetchImpl(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });
  const body = await response.json();
  if (!body.ok) {
    const retryAfter = body.parameters?.retry_after || null;
    const err = new ApiError(
      body.error_code === 429 ? 429 : 502,
      body.error_code === 429 ? 'TELEGRAM_RATE_LIMITED' : 'TELEGRAM_BOT_ERROR',
      body.description || `Telegram Bot API ${method} failed`,
      retryAfter ? { retryAfterSeconds: retryAfter } : undefined
    );
    err.retryAfterSeconds = retryAfter;
    throw err;
  }
  return body.result;
}

export async function getTelegramBotFileUrl(fileId, env, fetchImpl = fetch) {
  const fileInfo = await callTelegramBotApi('getFile', { file_id: fileId }, env, fetchImpl);
  if (!fileInfo?.file_path) {
    throw new ApiError(502, 'TELEGRAM_FILE_UNAVAILABLE', 'Telegram Bot API did not return a file_path.');
  }
  return `https://api.telegram.org/file/bot${env.telegramBotToken}/${fileInfo.file_path}`;
}

/**
 * Extracts normalized video/document metadata from a Telegram channel_post update.
 */
export function extractSourcePostMedia(update) {
  const post = update?.channel_post || update?.edited_channel_post;
  if (!post) return null;
  const chatId = String(post.chat?.id || '');
  const media = post.video || post.document;
  if (!media || !media.file_id) return null;

  const mime = media.mime_type || 'video/mp4';
  if (post.document && !mime.startsWith('video/')) {
    return null;
  }

  return {
    sourceChatId: chatId,
    sourceMessageId: post.message_id,
    fileId: media.file_id,
    fileUniqueId: media.file_unique_id || media.file_id,
    fileName: media.file_name || post.caption || `telegram_video_${post.message_id}.mp4`,
    caption: post.caption || '',
    mimeType: mime,
    fileSizeBytes: Number(media.file_size || 0),
    durationSeconds: Number(media.duration || 0)
  };
}
