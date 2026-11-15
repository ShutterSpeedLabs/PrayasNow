#!/usr/bin/env node
/**
 * Writes to Firestore using the credentials the Firebase CLI is already logged in with.
 *
 * Why this exists: the Node Firestore client refuses refresh-token credentials
 * ("must initialize the SDK with a certificate credential or application default
 * credentials"), so `seed_content.js` could only publish with a downloaded
 * service-account key. A machine that has `firebase login` but no key could not
 * publish at all.
 *
 * The Firestore REST API has no such restriction: a Bearer token minted from the
 * CLI's refresh token can read and write. So this module refreshes that token and
 * talks to `:commit` directly.
 *
 * The token is refreshed by google-auth-library, which caches it on the client, so
 * a long import does not re-authenticate per batch.
 */
const os = require('os');
const fs = require('fs');
const path = require('path');

const CLI_CONFIG = path.join(os.homedir(), '.config', 'configstore', 'firebase-tools.json');

/** Reads `.firebaserc` the same way the CLI does, so the default project is not duplicated here. */
function defaultProject(cwd = process.cwd()) {
  const rc = path.join(cwd, '.firebaserc');
  if (!fs.existsSync(rc)) return null;
  const parsed = JSON.parse(fs.readFileSync(rc, 'utf8'));
  return (parsed.projects && parsed.projects.default) || null;
}

/**
 * Encodes a JS value as a Firestore REST `Value`.
 *
 * Integer and double are distinguished deliberately: `updatedAtMs` and `points` are integers
 * and must not be stored as doubles, or every range query on them starts behaving differently.
 */
function encodeValue(value) {
  if (value === null || value === undefined) return { nullValue: null };
  if (typeof value === 'boolean') return { booleanValue: value };
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) throw new Error(`unsupported number: ${value}`);
    return Number.isInteger(value)
      ? { integerValue: String(value) }
      : { doubleValue: value };
  }
  if (typeof value === 'string') return { stringValue: value };
  if (Array.isArray(value)) return { arrayValue: { values: value.map(encodeValue) } };
  if (typeof value === 'object') {
    const fields = {};
    for (const [key, child] of Object.entries(value)) {
      // Firestore field names may not contain '.'; a pack that has one is malformed.
      if (key.includes('.')) throw new Error(`field name "${key}" contains a dot`);
      fields[key] = encodeValue(child);
    }
    return { mapValue: { fields } };
  }
  throw new Error(`unsupported value type: ${typeof value}`);
}

class RestBackend {
  constructor({ projectId, OAuth2Client, clientId, clientSecret, refreshToken, fetchImpl = fetch }) {
    if (!projectId) throw new Error('project id is required (pass --project or set a default in .firebaserc)');
    this.projectId = projectId;
    // Two bases, not one: `docs` is the Firestore resource path used inside request bodies,
    // while `base` is the REST URL. The API rejects a full URL in `update.name`.
    this.docs = `projects/${projectId}/databases/(default)/documents`;
    this.base = `https://firestore.googleapis.com/v1/${this.docs}`;
    this.fetchImpl = fetchImpl;
    this.client = new OAuth2Client(clientId, clientSecret);
    this.client.setCredentials({ refresh_token: refreshToken });
  }

  async token() {
    const { token } = await this.client.getAccessToken();
    if (!token) throw new Error('could not obtain an access token from the CLI login');
    return token;
  }

  async #request(method, url, body) {
    const token = await this.token();
    const response = await this.fetchImpl(url, {
      method,
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (!response.ok) {
      // Firestore puts the useful part in the body; surfacing only the status hides it.
      throw new Error(`${method} ${url} -> ${response.status}: ${(await response.text()).slice(0, 500)}`);
    }
    return response;
  }

  async #post(path, body) {
    const token = await this.token();
    const response = await this.fetchImpl(`${this.base}${path}`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    if (!response.ok) {
      throw new Error(`${path} -> ${response.status}: ${(await response.text()).slice(0, 500)}`);
    }
    return response.json();
  }

  /**
   * Writes a batch of `{collection, id, data}`.
   *
   * The REST `:commit` endpoint accepts up to 500 writes per call. Batches are kept well under
   * that so a single oversized question cannot push the whole request over the size limit.
   *
   * `onBatch` is called after each committed batch with the number written so far in *this*
   * call. The caller persists that, so a resumed run skips the writes it already paid for.
   * That matters on Spark, where a scan for "which documents already exist" would cost one
   * read per document and the read quota is smaller than the write one.
   *
   * A quota error is reported with what was already committed, because those writes are
   * durable: the caller can re-run and only pay for the rest.
   */
  async putAll(writes, { batchSize = 400, onBatch } = {}) {
    for (let offset = 0; offset < writes.length; offset += batchSize) {
      const slice = writes.slice(offset, offset + batchSize);
      const body = {
        writes: slice.map(({ collection, id, data }) => ({
          update: {
            // `update` (not `create`) so re-running a pack overwrites instead of failing on
            // documents that already exist, which is what the service-account path does too.
            name: `${this.docs}/${collection}/${encodeURIComponent(id)}`,
            fields: Object.fromEntries(
              Object.entries(data).map(([key, value]) => [key, encodeValue(value)])
            ),
          },
        })),
      };
      try {
        await this.#post(':commit', body);
      } catch (error) {
        // Firestore commits a request atomically, so a failed batch wrote nothing. `offset`
        // is therefore the number actually committed in this run, not offset + slice.length.
        const done = offset;
        if (/RESOURCE_EXHAUSTED|quota/i.test(error.message)) {
          const limit = new Error(
            `daily write quota reached; ${done} of ${writes.length} writes committed in this ` +
              `run (Firestore's free plan allows 20,000 writes/day). Re-run once the quota ` +
              `resets at midnight Pacific; progress is kept, so only the remainder is written.`
          );
          limit.cause = error;
          throw limit;
        }
        throw error;
      }
      const done = Math.min(offset + slice.length, writes.length);
      if (onBatch) await onBatch(done);
      if (done < writes.length) process.stdout.write(`\r  wrote ${done}/${writes.length}`);
    }
    if (writes.length) process.stdout.write('\n');
  }

  async read(collection, id) {
    return this.#request('GET', `${this.base}/${collection}/${encodeURIComponent(id)}`);
  }

  /** Used to clean up probe documents after a publish check. */
  async remove(collection, id) {
    return this.#request('DELETE', `${this.base}/${collection}/${encodeURIComponent(id)}`);
  }
}

/** Resolves a dependency from the functions workspace, which is the only place it is installed. */
function requireFromFunctions(name, projectRoot) {
  const candidates = [
    path.join(projectRoot, 'functions', 'node_modules', name),
    name,
  ];
  for (const candidate of candidates) {
    try {
      return require(candidate);
    } catch (error) {
      if (error.code !== 'MODULE_NOT_FOUND') throw error;
    }
  }
  throw new Error(`could not resolve ${name}; run \`npm install\` in functions/`);
}

/** Builds a REST backend from the CLI's stored login. */
function fromCliLogin({ projectId, projectRoot } = {}) {
  if (!fs.existsSync(CLI_CONFIG)) {
    throw new Error(`no Firebase CLI login found at ${CLI_CONFIG}; run \`firebase login\` first`);
  }
  const config = JSON.parse(fs.readFileSync(CLI_CONFIG, 'utf8'));
  const token = config.tokens && config.tokens.refresh_token;
  if (!token) throw new Error('the Firebase CLI login has no refresh token; run `firebase login` again');

  // Imported from the CLI's own copy so the client id/secret always match the token that was
  // issued, rather than a hard-coded pair that can drift.
  const api = require(path.join(projectRoot, 'node_modules', 'firebase-tools', 'lib', 'api.js'));
  const { OAuth2Client } = requireFromFunctions('google-auth-library', projectRoot);

  return new RestBackend({
    projectId: projectId || defaultProject(),
    OAuth2Client,
    clientId: api.clientId(),
    clientSecret: api.clientSecret(),
    refreshToken: token,
  });
}

module.exports = { RestBackend, fromCliLogin, encodeValue, defaultProject };