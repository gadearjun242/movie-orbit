import { logError } from '../middleware/requestLogger.js';

export class ApiError extends Error {
  constructor(statusCode, code, message, details = undefined) {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
    this.details = details;
  }
}

export function notFoundHandler(req, res) {
  res.status(404).json({
    error: {
      code: 'NOT_FOUND',
      message: `Route ${req.method} ${req.originalUrl} not found`,
      requestId: req.requestId || null
    }
  });
}

export function errorHandler(err, req, res, _next) {
  const statusCode = err instanceof ApiError ? err.statusCode : 500;
  const code = err instanceof ApiError ? err.code : 'INTERNAL_ERROR';
  const message =
    statusCode >= 500 && process.env.NODE_ENV === 'production'
      ? 'An unexpected internal error occurred'
      : err.message || 'An unexpected error occurred';

  if (statusCode >= 500) {
    logError('unhandled_api_error', {
      requestId: req.requestId || null,
      code,
      path: req.originalUrl,
      errorMessage: err.message
    });
  }

  res.status(statusCode).json({
    error: {
      code,
      message,
      requestId: req.requestId || null,
      ...(err.details ? { details: err.details } : {})
    }
  });
}

export function validateBody(schema) {
  return (req, _res, next) => {
    const parsed = schema.safeParse(req.body);
    if (!parsed.success) {
      return next(
        new ApiError(400, 'VALIDATION_ERROR', 'Invalid request payload', parsed.error.flatten())
      );
    }
    req.validatedBody = parsed.data;
    return next();
  };
}
