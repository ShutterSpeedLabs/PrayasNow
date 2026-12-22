const admin = require('firebase-admin');

let initialized = false;
let initError = null;

function initFirebase() {
  if (initialized) return admin;
  const projectId = process.env.FIREBASE_PROJECT_ID;
  const clientEmail = process.env.FIREBASE_CLIENT_EMAIL;
  const privateKey = process.env.FIREBASE_PRIVATE_KEY;

  if (!projectId || !clientEmail || !privateKey) {
    initError = 'Firebase Admin not configured. Set FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL and FIREBASE_PRIVATE_KEY in .env, then restart.';
    // eslint-disable-next-line no-console
    console.warn('[auth]', initError);
    return null;
  }

  try {
    admin.initializeApp({
      credential: admin.credential.cert({
        projectId,
        clientEmail,
        privateKey: privateKey.replace(/\\n/g, '\n'),
      }),
    });
    initialized = true;
    // eslint-disable-next-line no-console
    console.log('[auth] Firebase Admin initialized for project', projectId);
    return admin;
  } catch (err) {
    initError = err.message;
    // eslint-disable-next-line no-console
    console.error('[auth] Firebase Admin init failed:', err.message);
    return null;
  }
}

function getAuth() {
  if (!initialized) return null;
  return admin.auth();
}

function isAuthReady() {
  return initialized;
}

function getAuthError() {
  return initError;
}

module.exports = { initFirebase, getAuth, isAuthReady, getAuthError };
