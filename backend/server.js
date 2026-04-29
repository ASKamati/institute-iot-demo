// ─────────────────────────────────────────────────────────────
//  Institute Backend Server — Node.js
//  Features: REST API, MQTT broker bridge, geofence logic,
//            Firebase FCM push, WebSocket live map
//  Stack: Express + Aedes MQTT + Firebase Admin + Socket.io
// ─────────────────────────────────────────────────────────────

const express     = require('express');
const http        = require('http');
const socketIo    = require('socket.io');
const aedes       = require('aedes')();
const net         = require('net');
const jwt         = require('jsonwebtoken');
const bcrypt      = require('bcrypt');
const admin       = require('firebase-admin');
const sqlite3     = require('sqlite3').verbose();
require('dotenv').config();

// ── App setup ─────────────────────────────────────────────────
const app    = express();
const server = http.createServer(app);
const io     = socketIo(server, { cors: { origin: '*' } });

app.use(express.json());

// ── MQTT broker (port 1883) ───────────────────────────────────
const mqttServer = net.createServer(aedes.handle);
mqttServer.listen(1883, () => console.log('MQTT broker listening on :1883'));

// ── Firebase Admin (push notifications) ──────────────────────
// admin.initializeApp({
//   credential: admin.credential.cert(require('./firebase-service-account.json')),
// });

// ── Database (SQLite) ─────────────────────────────────────
const db = new sqlite3.Database('./database.db');

// Promisify db operations
db.query = (sql, params = []) => new Promise((resolve, reject) => {
  if (sql.trim().toUpperCase().startsWith('SELECT')) {
    db.all(sql, params, (err, rows) => {
      if (err) reject(err);
      else resolve({ rows });
    });
  } else {
    db.run(sql, params, function(err) {
      if (err) reject(err);
      else resolve({ lastID: this.lastID, changes: this.changes });
    });
  }
});

// Create tables if not exist
db.serialize(() => {
  db.run(`CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT, email TEXT UNIQUE,
    password_hash TEXT, role TEXT
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS students (
    id TEXT PRIMARY KEY, name TEXT, roll_number TEXT
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS student_relations (
    user_id INTEGER, student_id TEXT,
    FOREIGN KEY (user_id) REFERENCES users(id),
    FOREIGN KEY (student_id) REFERENCES students(id)
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS gps_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    lat REAL, lng REAL, inside INTEGER, created_at DATETIME DEFAULT CURRENT_TIMESTAMP
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS attendance (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    type TEXT, lat REAL, lng REAL, created_at DATE
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS sos_alerts (
    id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT,
    lat REAL, lng REAL, resolved INTEGER, created_at DATETIME DEFAULT CURRENT_TIMESTAMP
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS messages (
    id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT,
    sent_by INTEGER, target TEXT, created_at DATETIME DEFAULT CURRENT_TIMESTAMP
  )`);
  db.run(`CREATE TABLE IF NOT EXISTS fcm_tokens (
    user_id INTEGER PRIMARY KEY, token TEXT, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id)
  )`);
});

// ── In-memory geofence store (sync to DB in production) ───────
let geofenceZones = [
  {
    id: 'campus-main',
    name: 'Main campus',
    latMin: 15.3500, latMax: 15.3550,
    lngMin: 75.1350, lngMax: 75.1400,
  }
];

// ── Student location cache ─────────────────────────────────────
const studentLocations = {};   // studentId → { lat, lng, inside, updatedAt }

// ─────────────────────────────────────────────────────────────
//  MQTT event handlers
// ─────────────────────────────────────────────────────────────

aedes.on('publish', async (packet, client) => {
  if (!client) return;
  const topic   = packet.topic;
  const payload = packet.payload.toString();

  let data;
  try { data = JSON.parse(payload); } catch { return; }

  // ── GPS location update ───────────────────────────────────
  if (topic === 'gadget/gps') {
    const { studentId, lat, lng, inside } = data;
    const wasInside = studentLocations[studentId]?.inside;
    studentLocations[studentId] = { lat, lng, inside, updatedAt: new Date() };

    // Emit live update to Android app via WebSocket
    io.emit('location_update', { studentId, lat, lng, inside });

    // Geofence breach: was inside, now outside
    if (wasInside === true && inside === false) {
      await handleBreachAlert(studentId, lat, lng);
    }

    // Save to DB
    await db.query(
      `INSERT INTO gps_logs (student_id, lat, lng, inside, created_at)
       VALUES (?,?,?, ?, datetime('now'))`,
      [studentId, lat, lng, inside]
    );
  }

  // ── Attendance ────────────────────────────────────────────
  if (topic === 'gadget/attendance') {
    const { studentId, type, lat, lng } = data;
    await db.query(
      `INSERT OR IGNORE INTO attendance (student_id, type, lat, lng, created_at)
       VALUES (?,?,?, ?, date('now'))`,
      [studentId, type, lat, lng]
    );

    // Notify teacher + parent
    const tokens = await getFCMTokensForStudent(studentId, ['teacher', 'parent']);
    await sendPushNotification(tokens, {
      title: 'Attendance marked',
      body: `${studentId} entered campus`,
      data: { type: 'attendance', studentId },
    });

    io.emit('attendance_update', { studentId, type, at: new Date() });
  }

  // ── SOS ───────────────────────────────────────────────────
  if (topic === 'gadget/sos') {
    const { studentId, lat, lng } = data;
    console.log(`SOS from ${studentId} at ${lat},${lng}`);

    await db.query(
      `INSERT INTO sos_alerts (student_id, lat, lng, resolved, created_at)
       VALUES (?,?,?, 0, datetime('now'))`,
      [studentId, lat, lng]
    );

    const tokens = await getFCMTokensForStudent(studentId, ['teacher', 'parent', 'admin']);
    await sendPushNotification(tokens, {
      title: 'SOS alert',
      body: `${studentId} pressed SOS — tap for location`,
      data: { type: 'sos', studentId, lat: String(lat), lng: String(lng) },
    });

    io.emit('sos_alert', { studentId, lat, lng, at: new Date() });
  }
});

// ─────────────────────────────────────────────────────────────
async function handleBreachAlert(studentId, lat, lng) {
  const tokens = await getFCMTokensForStudent(studentId, ['teacher', 'parent']);
  await sendPushNotification(tokens, {
    title: 'Geofence breach',
    body: `${studentId} has left the campus zone`,
    data: { type: 'breach', studentId, lat: String(lat), lng: String(lng) },
  });

  // Trigger buzzer on gadget via MQTT
  aedes.publish({
    topic: `gadget/command/${studentId}`,
    payload: JSON.stringify({ cmd: 'alert', type: 'breach' }),
    qos: 1,
  }, () => {});

  io.emit('breach_alert', { studentId, lat, lng, at: new Date() });
}

// ─────────────────────────────────────────────────────────────
//  REST API
// ─────────────────────────────────────────────────────────────

// ── Auth middleware ───────────────────────────────────────────
function authMiddleware(req, res, next) {
  const token = req.headers['authorization']?.split(' ')[1];
  if (!token) return res.status(401).json({ error: 'No token' });
  try {
    req.user = jwt.verify(token, process.env.JWT_SECRET);
    next();
  } catch {
    res.status(401).json({ error: 'Invalid token' });
  }
}

function requireRole(...roles) {
  return (req, res, next) => {
    if (!roles.includes(req.user.role)) {
      return res.status(403).json({ error: 'Forbidden' });
    }
    next();
  };
}

// ── Login ─────────────────────────────────────────────────────
app.post('/api/auth/login', async (req, res) => {
  const { email, password } = req.body;
  db.get('SELECT * FROM users WHERE email=?', [email], async (err, user) => {
    if (err || !user) {
      return res.status(401).json({ error: 'Invalid credentials' });
    }
    const match = await bcrypt.compare(password, user.password_hash);
    if (!match) {
      return res.status(401).json({ error: 'Invalid credentials' });
    }
    const token = jwt.sign(
      { id: user.id, role: user.role, name: user.name },
      process.env.JWT_SECRET,
      { expiresIn: '7d' }
    );
    res.json({ token, role: user.role, name: user.name });
  });
});

// ── Attendance ────────────────────────────────────────────────
app.get('/api/attendance', authMiddleware, async (req, res) => {
  const { date } = req.query;
  const rows = await db.query(
    `SELECT a.*, s.name FROM attendance a
     JOIN students s ON s.id = a.student_id
     WHERE date(a.created_at) = ?
     ORDER BY a.created_at DESC`,
    [date || new Date().toISOString().slice(0, 10)]
  );
  res.json(rows.rows);
});

// ── Geofence CRUD (admin only) ────────────────────────────────
app.get('/api/geofence', authMiddleware, (req, res) => {
  res.json(geofenceZones);
});

app.post('/api/geofence', authMiddleware, requireRole('admin'), async (req, res) => {
  const zone = { id: Date.now().toString(), ...req.body };
  geofenceZones.push(zone);

  // Push updated zone to all gadgets
  aedes.publish({
    topic: 'gadget/geofence/update',
    payload: JSON.stringify({ type: 'geofence_update', ...zone }),
    qos: 1,
  }, () => {});

  res.status(201).json(zone);
});

// ── Broadcast message to gadget LCDs ─────────────────────────
app.post('/api/messages/broadcast', authMiddleware, requireRole('admin', 'teacher'), async (req, res) => {
  const { text, targetStudentIds } = req.body;

  const targets = targetStudentIds || ['ALL'];
  targets.forEach(id => {
    const topic = id === 'ALL'
      ? 'gadget/messages/ALL'
      : `gadget/messages/${id}`;
    aedes.publish({
      topic,
      payload: JSON.stringify({ type: 'message', text }),
      qos: 1,
    }, () => {});
  });

  await db.query(
    `INSERT INTO messages (text, sent_by, target, created_at)
     VALUES (?,?,?, datetime('now'))`,
    [text, req.user.id, JSON.stringify(targets)]
  );

  res.json({ sent: true, targets });
});

// ── SOS history ───────────────────────────────────────────────
app.get('/api/sos', authMiddleware, requireRole('admin', 'teacher'), async (req, res) => {
  const rows = await db.query(
    `SELECT s.*, st.name FROM sos_alerts s
     JOIN students st ON st.id = s.student_id
     ORDER BY s.created_at DESC LIMIT 50`
  );
  res.json(rows.rows);
});

app.patch('/api/sos/:id/resolve', authMiddleware, requireRole('admin', 'teacher'), async (req, res) => {
  await db.query('UPDATE sos_alerts SET resolved=1 WHERE id=?', [req.params.id]);
  res.json({ resolved: true });
});

// ── Register FCM token (called on app login) ──────────────────
app.post('/api/fcm-token', authMiddleware, async (req, res) => {
  const { token } = req.body;
  await db.query(
    `INSERT OR REPLACE INTO fcm_tokens (user_id, token, updated_at)
     VALUES (?,?, datetime('now'))`,
    [req.user.id, token]
  );
  res.json({ ok: true });
});

// ─────────────────────────────────────────────────────────────
//  Helpers
// ─────────────────────────────────────────────────────────────

async function getFCMTokensForStudent(studentId, roles) {
  const placeholders = roles.map(() => '?').join(',');
  const result = await db.query(
    `SELECT ft.token FROM fcm_tokens ft
     JOIN users u ON u.id = ft.user_id
     JOIN student_relations sr ON sr.user_id = u.id
     WHERE sr.student_id = ? AND u.role IN (${placeholders})`,
    [studentId, ...roles]
  );
  return result.rows.map(r => r.token);
}

async function sendPushNotification(tokens, { title, body, data }) {
  if (!tokens.length) return;
  console.log(`Push notification: ${title} - ${body} to ${tokens.length} tokens`);
  // const message = {
  //   notification: { title, body },
  //   data,
  //   tokens,
  // };
  // try {
  //   const response = await admin.messaging().sendEachForMulticast(message);
  //   console.log(`Push sent: ${response.successCount} ok, ${response.failureCount} failed`);
  // } catch (err) {
  //   console.error('FCM error:', err);
  // }
}

// ─────────────────────────────────────────────────────────────
//  Socket.io — live map connection from Android app
// ─────────────────────────────────────────────────────────────
io.use((socket, next) => {
  const token = socket.handshake.auth.token;
  try {
    socket.user = jwt.verify(token, process.env.JWT_SECRET);
    next();
  } catch {
    next(new Error('Unauthorized'));
  }
});

io.on('connection', (socket) => {
  console.log(`App connected: ${socket.user.role} — ${socket.user.name}`);
  // Send current snapshot of all student locations on connect
  socket.emit('location_snapshot', studentLocations);
});

// ─────────────────────────────────────────────────────────────
const PORT = process.env.PORT || 3000;
server.listen(PORT, () => console.log(`Server running on :${PORT}`));
