const { getAuth, isAuthReady, getAuthError } = require('../models/firebase');

/**
 * Verify Firebase ID token from the Authorization header.
 *
 * Client sends:  Authorization: Bearer <Firebase ID token>
 * On success:    req.firebaseUser = { uid, email, name, picture, ... }
 * On failure:    401
 */
async function requireAuth(req, res, next) {
  if (!isAuthReady()) {
    return res.status(503).json({ error: getAuthError() || 'Firebase Auth not configured. Please contact support.' });
  }
  const header = req.headers.authorization || '';
  const parts = header.split(' ');
  if (parts.length !== 2 || parts[0].toLowerCase() !== 'bearer') {
    return res.status(401).json({ error: 'Missing or malformed Authorization header. Use: Bearer <Firebase ID token>' });
  }

  const idToken = parts[1];
  try {
    const decoded = await getAuth().verifyIdToken(idToken);
    req.firebaseUser = {
      uid: decoded.uid,
      email: decoded.email,
      emailVerified: decoded.email_verified,
      name: decoded.name,
      picture: decoded.picture,
      provider: decoded.firebase && decoded.firebase.sign_in_provider,
    };
    return next();
  } catch (err) {
    // eslint-disable-next-line no-console
    console.error('[auth] ID token verification failed:', err.message);
    return res.status(401).json({ error: 'Invalid or expired Firebase ID token. Sign in again.' });
  }
}

/**
 * Optional auth — sets req.firebaseUser when a valid token is present,
 * but continues without one when absent. Useful for public pages.
 */
async function optionalAuth(req, res, next) {
  if (!isAuthReady()) {
    return next();
  }
  const header = req.headers.authorization || '';
  const parts = header.split(' ');
  if (parts.length === 2 && parts[0].toLowerCase() === 'bearer') {
    try {
      const decoded = await getAuth().verifyIdToken(parts[1]);
      req.firebaseUser = {
        uid: decoded.uid,
        email: decoded.email,
        emailVerified: decoded.email_verified,
        name: decoded.name,
        picture: decoded.picture,
      };
    } catch (err) {
      // ignore — leave req.firebaseUser undefined
    }
  }
  return next();
}

module.exports = { requireAuth, optionalAuth };
