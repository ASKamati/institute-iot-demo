// ─────────────────────────────────────────────────────────────
//  Institute Gadget Firmware — ESP32
//  Features: GPS tracking, geofence detection, SOS button,
//            auto attendance, LCD display, buzzer + vibration
//  Hardware: ESP32 + Neo-6M GPS + SSD1306 OLED + SIM800L GSM
// ─────────────────────────────────────────────────────────────

#include <Wire.h>
#include <Adafruit_SSD1306.h>
#include <TinyGPS++.h>
#include <HardwareSerial.h>
#include <WiFi.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>

// ── WiFi credentials ──────────────────────────────────────────
const char* WIFI_SSID     = "Institute_WiFi";
const char* WIFI_PASSWORD = "yourpassword";

// ── MQTT broker (your backend server IP) ─────────────────────
const char* MQTT_SERVER   = "192.168.1.3";
const int   MQTT_PORT     = 1883;
const char* STUDENT_ID    = "STU001";
const char* STUDENT_NAME  = "RAVI K.";

// ── MQTT topics ───────────────────────────────────────────────
#define TOPIC_GPS       "gadget/gps"
#define TOPIC_SOS       "gadget/sos"
#define TOPIC_ATTENDANCE "gadget/attendance"
#define TOPIC_MESSAGES  "gadget/messages/STU001"   // server → gadget

// ── Pin definitions ───────────────────────────────────────────
#define GPS_RX_PIN   16
#define GPS_TX_PIN   17
#define GSM_RX_PIN   26
#define GSM_TX_PIN   27
#define SOS_BTN_PIN  34    // active LOW, internal pull-up
#define BUZZER_PIN   25
#define VIBRATE_PIN  32
#define OLED_SDA     21
#define OLED_SCL     22

// ── OLED setup ────────────────────────────────────────────────
#define SCREEN_WIDTH  128
#define SCREEN_HEIGHT 64
Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, -1);

// ── GPS + serial ──────────────────────────────────────────────
TinyGPSPlus     gps;
HardwareSerial  gpsSerial(1);
HardwareSerial  gsmSerial(2);

// ── WiFi + MQTT clients ───────────────────────────────────────
WiFiClient     wifiClient;
PubSubClient   mqtt(wifiClient);

// ── State ─────────────────────────────────────────────────────
bool    insideGeofence    = false;
bool    attendanceMarked  = false;
bool    sosActive         = false;
String  currentMessage    = "--";
float   currentLat        = 0.0;
float   currentLng        = 0.0;

unsigned long lastGpsSend    = 0;
unsigned long lastDisplayUpdate = 0;
const long    GPS_INTERVAL   = 5000;    // send GPS every 5 sec
const long    DISPLAY_INTERVAL = 1000;

// ── Geofence polygon (admin-defined, synced from server) ──────
// Simple bounding box for demo; use ray-casting for polygons
float FENCE_LAT_MIN = 15.3500;
float FENCE_LAT_MAX = 15.3550;
float FENCE_LNG_MIN = 75.1350;
float FENCE_LNG_MAX = 75.1400;

// ─────────────────────────────────────────────────────────────
void setup() {
  Serial.begin(115200);
  gpsSerial.begin(9600, SERIAL_8N1, GPS_RX_PIN, GPS_TX_PIN);
  gsmSerial.begin(9600, SERIAL_8N1, GSM_RX_PIN, GSM_TX_PIN);

  pinMode(SOS_BTN_PIN, INPUT_PULLUP);
  pinMode(BUZZER_PIN, OUTPUT);
  pinMode(VIBRATE_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);
  digitalWrite(VIBRATE_PIN, LOW);

  Wire.begin(OLED_SDA, OLED_SCL);
  if (!display.begin(SSD1306_SWITCHCAPVCC, 0x3C)) {
    Serial.println("OLED init failed");
  }
  showBootScreen();

  connectWiFi();
  mqtt.setServer(MQTT_SERVER, MQTT_PORT);
  mqtt.setCallback(onMqttMessage);
  connectMQTT();
}

// ─────────────────────────────────────────────────────────────
void loop() {
  // Feed GPS parser
  while (gpsSerial.available()) {
    gps.encode(gpsSerial.read());
  }

  if (!mqtt.connected()) connectMQTT();
  mqtt.loop();

  // SOS button check (debounced)
  if (digitalRead(SOS_BTN_PIN) == LOW) {
    delay(50);
    if (digitalRead(SOS_BTN_PIN) == LOW) {
      triggerSOS();
      delay(2000);   // debounce hold
    }
  }

  // GPS send + geofence check
  if (millis() - lastGpsSend >= GPS_INTERVAL && gps.location.isValid()) {
    currentLat = gps.location.lat();
    currentLng = gps.location.lng();
    sendGPSData();
    checkGeofence();
    lastGpsSend = millis();
  }

  // Refresh display
  if (millis() - lastDisplayUpdate >= DISPLAY_INTERVAL) {
    updateDisplay();
    lastDisplayUpdate = millis();
  }
}

// ─────────────────────────────────────────────────────────────
void checkGeofence() {
  bool nowInside = (currentLat >= FENCE_LAT_MIN &&
                    currentLat <= FENCE_LAT_MAX &&
                    currentLng >= FENCE_LNG_MIN &&
                    currentLng <= FENCE_LNG_MAX);

  if (nowInside && !insideGeofence) {
    // Just entered → mark attendance
    insideGeofence = true;
    if (!attendanceMarked) {
      markAttendance();
      attendanceMarked = true;
    }
    stopAlert();
  } else if (!nowInside && insideGeofence) {
    // Just left → breach alert
    insideGeofence = false;
    attendanceMarked = false;
    triggerBreachAlert();
  }
}

void sendGPSData() {
  StaticJsonDocument<200> doc;
  doc["studentId"]  = STUDENT_ID;
  doc["lat"]        = currentLat;
  doc["lng"]        = currentLng;
  doc["inside"]     = insideGeofence;
  doc["timestamp"]  = millis();

  char buf[200];
  serializeJson(doc, buf);
  mqtt.publish(TOPIC_GPS, buf);
}

void markAttendance() {
  StaticJsonDocument<128> doc;
  doc["studentId"] = STUDENT_ID;
  doc["type"]      = "entry";
  doc["lat"]       = currentLat;
  doc["lng"]       = currentLng;

  char buf[128];
  serializeJson(doc, buf);
  mqtt.publish(TOPIC_ATTENDANCE, buf);

  // Short confirmation buzz
  digitalWrite(BUZZER_PIN, HIGH);
  delay(100);
  digitalWrite(BUZZER_PIN, LOW);
  delay(100);
  digitalWrite(BUZZER_PIN, HIGH);
  delay(100);
  digitalWrite(BUZZER_PIN, LOW);
}

void triggerBreachAlert() {
  // Continuous buzz + vibration
  digitalWrite(BUZZER_PIN, HIGH);
  digitalWrite(VIBRATE_PIN, HIGH);
  sosActive = false;

  StaticJsonDocument<128> doc;
  doc["studentId"] = STUDENT_ID;
  doc["type"]      = "breach";
  doc["lat"]       = currentLat;
  doc["lng"]       = currentLng;

  char buf[128];
  serializeJson(doc, buf);
  mqtt.publish(TOPIC_GPS, buf);  // server detects breach and notifies app
}

void triggerSOS() {
  if (sosActive) return;
  sosActive = true;

  // Rapid buzz pattern
  for (int i = 0; i < 5; i++) {
    digitalWrite(BUZZER_PIN, HIGH);
    digitalWrite(VIBRATE_PIN, HIGH);
    delay(200);
    digitalWrite(BUZZER_PIN, LOW);
    digitalWrite(VIBRATE_PIN, LOW);
    delay(100);
  }

  StaticJsonDocument<128> doc;
  doc["studentId"] = STUDENT_ID;
  doc["lat"]       = currentLat;
  doc["lng"]       = currentLng;
  doc["battery"]   = 85;  // read from ADC in real hardware

  char buf[128];
  serializeJson(doc, buf);
  mqtt.publish(TOPIC_SOS, buf);
}

void stopAlert() {
  digitalWrite(BUZZER_PIN, LOW);
  digitalWrite(VIBRATE_PIN, LOW);
}

// ─────────────────────────────────────────────────────────────
void onMqttMessage(char* topic, byte* payload, unsigned int length) {
  String msg = "";
  for (unsigned int i = 0; i < length; i++) msg += (char)payload[i];

  StaticJsonDocument<256> doc;
  deserializeJson(doc, msg);

  String type = doc["type"] | "msg";

  if (type == "message") {
    currentMessage = doc["text"] | "--";
  } else if (type == "geofence_update") {
    // Admin updated the geofence polygon
    FENCE_LAT_MIN = doc["latMin"];
    FENCE_LAT_MAX = doc["latMax"];
    FENCE_LNG_MIN = doc["lngMin"];
    FENCE_LNG_MAX = doc["lngMax"];
  }
}

// ─────────────────────────────────────────────────────────────
void updateDisplay() {
  display.clearDisplay();
  display.setTextColor(SSD1306_WHITE);
  display.setTextSize(1);

  // Row 1 — student name
  display.setCursor(0, 0);
  display.print("STUDENT: ");
  display.println(STUDENT_NAME);

  // Row 2 — status
  display.setCursor(0, 12);
  if (sosActive) {
    display.print("STATUS : SOS SENT!");
  } else if (insideGeofence) {
    display.print("STATUS : INSIDE   ");
  } else {
    display.print("STATUS : OUTSIDE!");
  }

  // Row 3 — GPS fix
  display.setCursor(0, 24);
  display.print("GPS    : ");
  display.println(gps.location.isValid() ? "OK" : "SEARCHING");

  // Row 4 — latest message (scrolling if long)
  display.setCursor(0, 36);
  display.print("MSG: ");
  String msgLine = currentMessage;
  if (msgLine.length() > 16) msgLine = msgLine.substring(0, 16);
  display.println(msgLine);

  // Row 5 — WiFi indicator
  display.setCursor(0, 50);
  display.print("WIFI:");
  display.print(WiFi.status() == WL_CONNECTED ? "OK" : "NO");
  display.print(" MQTT:");
  display.print(mqtt.connected() ? "OK" : "NO");

  display.display();
}

void showBootScreen() {
  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(20, 20);
  display.println("INSTITUTE GADGET");
  display.setCursor(30, 35);
  display.println("Initializing...");
  display.display();
  delay(1500);
}

// ─────────────────────────────────────────────────────────────
void connectWiFi() {
  display.clearDisplay();
  display.setCursor(0, 20);
  display.println("Connecting WiFi...");
  display.display();

  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  int attempts = 0;
  while (WiFi.status() != WL_CONNECTED && attempts < 20) {
    delay(500);
    attempts++;
  }
  if (WiFi.status() == WL_CONNECTED) {
    Serial.println("WiFi connected: " + WiFi.localIP().toString());
  } else {
    Serial.println("WiFi failed — falling back to GSM");
    // GSM fallback: initGSM();
  }
}

void connectMQTT() {
  int attempts = 0;
  while (!mqtt.connected() && attempts < 5) {
    String clientId = "gadget-" + String(STUDENT_ID);
    if (mqtt.connect(clientId.c_str())) {
      mqtt.subscribe(TOPIC_MESSAGES);
      mqtt.subscribe("gadget/geofence/update");
      Serial.println("MQTT connected");
    } else {
      delay(2000);
      attempts++;
    }
  }
}
