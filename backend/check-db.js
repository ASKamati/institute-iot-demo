const Database = require('better-sqlite3');
const db = new Database('./database.db');
const tables = db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all();
console.log('Tables found:', JSON.stringify(tables, null, 2));
