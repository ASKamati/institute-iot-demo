# Institute IoT System — Demo Setup

## Project structure
```
institute-demo/
├── gadget/
│   └── gadget_firmware.ino      ← Flash to ESP32
├── backend/
│   └── server.js                ← Node.js server
└── android/
    └── ParentDashboardFragment.kt ← Android app fragment
```

---

## 1. Backend setup

### Prerequisites
- Node.js 18+
- PostgreSQL (or swap for Firebase Firestore)
- Firebase project with FCM enabled

### Install
```bash
cd backend
npm install express socket.io aedes jsonwebtoken bcrypt firebase-admin pg dotenv
```

### .env file
```
DATABASE_URL=postgresql://user:pass@localhost:5432/institute
JWT_SECRET=your-secret-key
PORT=3000
```

### Database tables (run once)
```sql
CREATE TABLE users (
  id SERIAL PRIMARY KEY,
  name TEXT, email TEXT UNIQUE,
  password_hash TEXT, role TEXT   -- 'parent','teacher','admin'
);
CREATE TABLE students (
  id TEXT PRIMARY KEY, name TEXT, roll_number TEXT
);
CREATE TABLE student_relations (
  user_id INT REFERENCES users(id),
  student_id TEXT REFERENCES students(id)
);
CREATE TABLE gps_logs (
  id SERIAL PRIMARY KEY, student_id TEXT,
  lat FLOAT, lng FLOAT, inside BOOLEAN, created_at TIMESTAMPTZ
);
CREATE TABLE attendance (
  id SERIAL PRIMARY KEY, student_id TEXT,
  type TEXT, lat FLOAT, lng FLOAT, created_at DATE UNIQUE
);
CREATE TABLE sos_alerts (
  id SERIAL PRIMARY KEY, student_id TEXT,
  lat FLOAT, lng FLOAT, resolved BOOLEAN, created_at TIMESTAMPTZ
);
CREATE TABLE messages (
  id SERIAL PRIMARY KEY, text TEXT,
  sent_by INT, target JSONB, created_at TIMESTAMPTZ
);
CREATE TABLE fcm_tokens (
  user_id INT PRIMARY KEY REFERENCES users(id),
  token TEXT, updated_at TIMESTAMPTZ
);
```

### Run
```bash
node server.js
```

---

## 2. Gadget setup

### Hardware
| Component | Part | Connection |
|---|---|---|
| MCU | ESP32 DevKit | — |
| GPS | Neo-6M | TX→GPIO16, RX→GPIO17 |
| GSM | SIM800L | TX→GPIO26, RX→GPIO27 |
| OLED | SSD1306 128×64 I2C | SDA→GPIO21, SCL→GPIO22 |
| Buzzer | Active buzzer | GPIO25 |
| Vibration | Vibration motor module | GPIO32 |
| SOS button | Push button | GPIO34 → GND |
| Battery | 3.7V LiPo + TP4056 charger | VIN |

### Arduino libraries (install via Library Manager)
- `Adafruit SSD1306`
- `Adafruit GFX`
- `TinyGPS++`
- `PubSubClient`
- `ArduinoJson`

### Flash steps
1. Open `gadget_firmware.ino` in Arduino IDE
2. Set board to **ESP32 Dev Module**
3. Update `WIFI_SSID`, `WIFI_PASSWORD`, `MQTT_SERVER`, `STUDENT_ID`
4. Upload

---

## 3. Android app setup

### Dependencies (build.gradle)
```kotlin
implementation("com.google.android.gms:play-services-maps:18.2.0")
implementation("io.socket:socket.io-client:2.1.0")
implementation("com.squareup.retrofit2:retrofit:2.9.0")
implementation("com.google.firebase:firebase-messaging:23.4.0")
implementation("com.google.dagger:hilt-android:2.50")
```

### Replace in code
- `YOUR_SERVER_IP` → your server IP or domain
- `R.id.map_fragment` → your map fragment ID in XML
- `R.layout.item_notification` → your notification card layout

### Notification channels (create in Application.onCreate)
```kotlin
listOf("sos_channel","breach_channel","attendance_channel","general_channel")
  .forEach { id ->
    val channel = NotificationChannel(id, id, NotificationManager.IMPORTANCE_HIGH)
    getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
  }
```

---

## Event flow summary

| Event | Gadget | Backend | App |
|---|---|---|---|
| Enter campus | GPS inside zone | Auto-mark attendance, notify | Green badge, attendance notif |
| Leave campus | Buzz + vibrate | Breach alert via FCM | Red badge, breach notif |
| SOS press | Buzz pattern, LCD update | Store alert, FCM to all | SOS notif, map pin |
| Admin message | LCD displays text | MQTT publish to gadget topic | Broadcast confirmed |
