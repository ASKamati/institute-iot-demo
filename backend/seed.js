const sqlite3 = require('sqlite3').verbose();
const bcrypt = require('bcrypt');

const db = new sqlite3.Database('./database.db');

db.serialize(async () => {

  // Create tables
  db.run(`CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT, email TEXT UNIQUE,
    password_hash TEXT, role TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS students (
    id TEXT PRIMARY KEY, name TEXT, roll_number TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS student_relations (
    user_id INTEGER, student_id TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS gps_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    lat REAL, lng REAL, inside INTEGER, created_at TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS attendance (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    type TEXT, lat REAL, lng REAL, created_at TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS sos_alerts (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    lat REAL, lng REAL, resolved INTEGER DEFAULT 0, created_at TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS messages (
    id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT,
    sent_by INTEGER, target TEXT, created_at TEXT
  )`);

  db.run(`CREATE TABLE IF NOT EXISTS fcm_tokens (
    user_id INTEGER PRIMARY KEY, token TEXT, updated_at TEXT
  )`);

  console.log('Tables created.');

  // Hash passwords
  const adminHash   = await bcrypt.hash('admin123', 10);
  const teacherHash = await bcrypt.hash('teacher123', 10);
  const parentHash  = await bcrypt.hash('parent123', 10);

  // Insert users
  db.run(`INSERT OR IGNORE INTO users (name, email, password_hash, role)
    VALUES ('Admin User', 'admin@institute.com', '${adminHash}', 'admin')`);

  db.run(`INSERT OR IGNORE INTO users (name, email, password_hash, role)
    VALUES ('Sunita Murthy', 'teacher@institute.com', '${teacherHash}', 'teacher')`);

  db.run(`INSERT OR IGNORE INTO users (name, email, password_hash, role)
    VALUES ('Priya Kulkarni', 'parent@institute.com', '${parentHash}', 'parent')`);

  // Insert a test student
  db.run(`INSERT OR IGNORE INTO students (id, name, roll_number)
    VALUES ('STU001', 'Ravi Kulkarni', 'ROLL001')`);

  // Link parent to student
  db.run(`INSERT OR IGNORE INTO student_relations (user_id, student_id)
    SELECT id, 'STU001' FROM users WHERE email='parent@institute.com'`);

  console.log('');
  console.log('Seed complete! Test accounts:');
  console.log('  Admin   → admin@institute.com   / admin123');
  console.log('  Teacher → teacher@institute.com / teacher123');
  console.log('  Parent  → parent@institute.com  / parent123');
  console.log('');
  console.log('Now run: node server.js');

  db.close();
});
