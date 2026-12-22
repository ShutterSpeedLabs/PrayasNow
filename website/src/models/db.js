const mysql = require('mysql2/promise');
const path = require('path');
// Load the app-root .env (works for the repo copy, TestWebsite, and the deployed app).
require('dotenv').config({ path: path.join(__dirname, '..', '..', '.env') });

let pool = null;

function getPool() {
  if (!pool) {
    pool = mysql.createPool({
      host: process.env.DB_HOST || 'srv1089.hstgr.io',
      port: process.env.DB_PORT || 3306,
      database: process.env.DB_NAME || 'u808274134_prayasnow',
      user: process.env.DB_USER || 'u808274134_prayasnow',
      password: process.env.DB_PASSWORD || '',
      waitForConnections: true,
      connectionLimit: 10,
      queueLimit: 0,
    });
  }
  return pool;
}

async function query(text, params = []) {
  const conn = getPool();
  // Convert $1, $2 placeholders to ?
  let sql = text;
  sql = sql.replace(/\$\d+/g, '?');
  const [rows] = await conn.query(sql, params);
  return { rows, rowCount: rows.length };
}

async function getClient() {
  const conn = await getPool().getConnection();
  return {
    query: (text, params) => {
      let sql = text;
      sql = sql.replace(/\$\d+/g, '?');
      return conn.query(sql, params);
    },
    release: () => conn.release(),
  };
}

module.exports = { pool: getPool(), query, getClient };
