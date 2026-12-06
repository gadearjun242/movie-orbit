import { ApiError } from '../middleware/errorHandler.js';
import { verifyAdminToken, verifyUserAccessToken } from '../security/tokens.js';

export function extractBearerToken(req) {
  const header = req.headers.authorization || '';
  if (!header.startsWith('Bearer ')) {
    return null;
  }
  return header.slice(7).trim() || null;
}

export function requireUserAuth(env, store) {
  return async (req, _res, next) => {
    const token = extractBearerToken(req);
    if (!token) {
      return next(new ApiError(401, 'UNAUTHORIZED', 'Authentication token is required.'));
    }

    try {
      const claims = verifyUserAccessToken(token, env);
      const user = await store.findUserByPublicId(claims.sub);
      if (!user || user.accountStatus !== 'ACTIVE') {
        return next(new ApiError(401, 'ACCOUNT_INACTIVE', 'User account is unavailable or deleted.'));
      }
      req.user = user;
      req.authClaims = claims;
      return next();
    } catch {
      return next(new ApiError(401, 'INVALID_TOKEN', 'Session expired or invalid. Please sign in again.'));
    }
  };
}

export function optionalUserAuth(env, store) {
  return async (req, _res, next) => {
    const token = extractBearerToken(req);
    if (!token) {
      req.user = null;
      return next();
    }
    try {
      const claims = verifyUserAccessToken(token, env);
      const user = await store.findUserByPublicId(claims.sub);
      req.user = user && user.accountStatus === 'ACTIVE' ? user : null;
    } catch {
      req.user = null;
    }
    return next();
  };
}

export function requireAdminAuth(env, store, allowedRoles = []) {
  return async (req, _res, next) => {
    const token = extractBearerToken(req);
    if (!token) {
      return next(new ApiError(401, 'ADMIN_UNAUTHORIZED', 'Administrator token required.'));
    }
    try {
      const claims = verifyAdminToken(token, env);
      const admin = await store.findAdminByPublicId(claims.sub);
      if (!admin || !admin.active) {
        return next(new ApiError(401, 'ADMIN_INACTIVE', 'Administrator account is inactive.'));
      }
      if (allowedRoles.length > 0 && !allowedRoles.includes(admin.role)) {
        return next(new ApiError(403, 'FORBIDDEN', 'Insufficient administrator role permissions.'));
      }
      req.admin = admin;
      return next();
    } catch {
      return next(new ApiError(401, 'ADMIN_INVALID_TOKEN', 'Administrator session expired or invalid.'));
    }
  };
}
