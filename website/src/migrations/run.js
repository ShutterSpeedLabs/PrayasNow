const path = require('path');
const fs = require('fs');
const { query } = require('../models/db');

const MIGRATIONS_DIR = path.join(__dirname);

/**
 * Ensure the migrations tracking table exists.
 */
async function ensureMigrationsTable() {
  await query(`
    CREATE TABLE IF NOT EXISTS schema_migrations (
      filename VARCHAR(255) PRIMARY KEY,
      applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
    )
  `);
}

/**
 * Get list of already-applied migration filenames.
 */
async function appliedMigrations() {
  const { rows } = await query('SELECT filename FROM schema_migrations ORDER BY filename');
  return rows.map((r) => r.filename);
}

/**
 * Run all pending migrations in filename order.
 */
async function runMigrations() {
  await ensureMigrationsTable();
  const applied = await appliedMigrations();
  const files = fs
    .readdirSync(MIGRATIONS_DIR)
    .filter((f) => f.endsWith('.sql'))
    .sort();

  for (const file of files) {
    if (applied.includes(file)) continue;
    const sql = fs.readFileSync(path.join(MIGRATIONS_DIR, file), 'utf8');
    // Strip single-line comments (-- ...) then split into statements by semicolon
    const stripped = sql
      .split('\n')
      .map((line) => {
        const commentIdx = line.indexOf('--');
        if (commentIdx >= 0) return line.slice(0, commentIdx);
        return line;
      })
      .join('\n');
    const statements = stripped
      .split(';')
      .map((s) => s.trim())
      .filter((s) => s.length > 0);
    for (const stmt of statements) {
      await query(stmt);
    }
    await query('INSERT INTO schema_migrations (filename) VALUES (?)', [file]);
    // eslint-disable-next-line no-console
    console.log('[migrate] applied', file);
  }
  // eslint-disable-next-line no-console
  console.log('[migrate] done');
}

if (require.main === module) {
  runMigrations()
    .then(() => process.exit(0))
    .catch((err) => {
      // eslint-disable-next-line no-console
      console.error('[migrate] failed:', err);
      process.exit(1);
    });
}

module.exports = { runMigrations };
