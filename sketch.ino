/*
  Mann Kaval: Wokwi ESP32 NPK node
  - 4 slide potentiometers stand in for the sensors: N, P, K and soil moisture
  - EDGE LOGIC on the ESP32: median filter, crop limits, hysteresis, max 1 alert per problem per 24 h
  - Every 20 s the reading is uploaded to ThingSpeak channel 3583171
  - The Mann Kaval app (Live mode) reads the channel and sends the SMS from the phone
  - Optional: set USE_TWILIO 1 to send the SMS directly from the ESP32 (stands in for the GSM module)
*/
#include <WiFi.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>

// ---------- Wi-Fi (Wokwi's built-in network) ----------
const char* WIFI_SSID = "Wokwi-GUEST";
const char* WIFI_PASS = "";

// ---------- ThingSpeak ----------
const char* TS_WRITE_KEY = "YOUR_THINGSPEAK_WRITE_KEY";   // channel 3583171
const unsigned long UPLOAD_EVERY_MS = 20000;      // free plan: at least 15 s between writes

// ---------- Optional direct SMS via Twilio (needs a Twilio account) ----------
#define USE_TWILIO 0
const char* TW_SID   = "ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx";
const char* TW_TOKEN = "your_auth_token";
const char* TW_FROM  = "+1xxxxxxxxxx";            // your Twilio number
const char* FARMER_PHONE = "+91XXXXXXXXXX";       // registered phone number

// ---------- Pins ----------
const int PIN_N = 34, PIN_P = 35, PIN_K = 32, PIN_M = 33, PIN_LED = 2;

// ---------- Ranges the sliders represent ----------
const float N_MAX = 400, P_MAX = 40, K_MAX = 300, M_MAX = 60;   // mg/kg, mg/kg, mg/kg, % VWC

// ---------- Alert limits (paddy; same as the app) ----------
const float N_LOW = 125, P_LOW = 4.5, K_LOW = 49, M_DRY = 38;
const float N_HYST = 8, P_HYST = 0.5, K_HYST = 4, M_HYST = 3;
const unsigned long ALERT_GAP_MS = 24UL * 3600UL * 1000UL;      // 1 SMS per problem per 24 h

struct Alert { const char* name; bool on; unsigned long lastSent; bool everSent; };
Alert alerts[4] = { {"Nitrogen LOW", false, 0, false}, {"Phosphorus LOW", false, 0, false},
                    {"Potassium LOW", false, 0, false}, {"Soil DRY", false, 0, false} };

unsigned long lastUpload = 0;

// Median of 9 readings, scaled to 0..maxVal
float readSensor(int pin, float maxVal) {
  int v[9];
  for (int i = 0; i < 9; i++) { v[i] = analogRead(pin); delay(5); }
  for (int i = 1; i < 9; i++) { int x = v[i], j = i - 1; while (j >= 0 && v[j] > x) { v[j + 1] = v[j]; j--; } v[j + 1] = x; }
  return v[4] * maxVal / 4095.0;
}

void connectWiFi() {
  if (WiFi.status() == WL_CONNECTED) return;
  Serial.print("Connecting to Wi-Fi");
  WiFi.begin(WIFI_SSID, WIFI_PASS, 6);
  while (WiFi.status() != WL_CONNECTED) { delay(250); Serial.print("."); }
  Serial.println(" connected");
}

bool uploadThingSpeak(float n, float p, float k, float m) {
  WiFiClientSecure client; client.setInsecure();            // HTTPS (ThingSpeak refuses plain HTTP)
  HTTPClient http;
  String url = String("https://api.thingspeak.com/update?api_key=") + TS_WRITE_KEY +
               "&field1=" + String(m, 1) + "&field2=" + String(n, 0) +
               "&field3=" + String(p, 1) + "&field4=" + String(k, 0) +
               "&field6=29.5&field7=" + String(0.17 + m * 0.0065, 2);
  http.begin(client, url);
  int code = http.GET();
  String body = http.getString();
  http.end();
  Serial.printf("ThingSpeak: HTTP %d, entry %s\n", code, body.c_str());
  return code == 200 && body != "0";
}

#if USE_TWILIO
bool sendSmsTwilio(const String& text) {
  WiFiClientSecure client; client.setInsecure();            // simulation only
  HTTPClient http;
  String url = String("https://api.twilio.com/2010-04-01/Accounts/") + TW_SID + "/Messages.json";
  http.begin(client, url);
  http.setAuthorization(TW_SID, TW_TOKEN);
  http.addHeader("Content-Type", "application/x-www-form-urlencoded");
  String body = "To=" + String(FARMER_PHONE) + "&From=" + String(TW_FROM) + "&Body=" + text;
  body.replace("+91", "%2B91"); body.replace("From=+", "From=%2B"); body.replace(" ", "+");
  int code = http.POST(body);
  Serial.printf("Twilio SMS: HTTP %d\n", code);
  http.end();
  return code == 201;
}
#endif

// Edge decision: raise below the limit, clear only after recovering past the margin
void checkAlert(int i, float value, float low, float hyst) {
  Alert& a = alerts[i];
  if (!a.on && value < low) {
    a.on = true;
    if (!a.everSent || millis() - a.lastSent >= ALERT_GAP_MS) {
      a.everSent = true; a.lastSent = millis();
      String msg = String("Mann Kaval ALERT: ") + a.name + " (" + String(value, 1) + ")";
      Serial.println(">> " + msg);
#if USE_TWILIO
      sendSmsTwilio(msg);
#endif
    } else {
      Serial.printf(">> %s again, SMS held back (one already sent in 24 h)\n", a.name);
    }
  } else if (a.on && value >= low + hyst) {
    a.on = false;
    Serial.printf(">> %s back to normal\n", a.name);
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PIN_LED, OUTPUT);
  analogReadResolution(12);
  connectWiFi();
}

void loop() {
  float n = readSensor(PIN_N, N_MAX), p = readSensor(PIN_P, P_MAX);
  float k = readSensor(PIN_K, K_MAX), m = readSensor(PIN_M, M_MAX);
  Serial.printf("N %.0f  P %.1f  K %.0f mg/kg  Moisture %.1f %%\n", n, p, k, m);

  checkAlert(0, n, N_LOW, N_HYST);
  checkAlert(1, p, P_LOW, P_HYST);
  checkAlert(2, k, K_LOW, K_HYST);
  checkAlert(3, m, M_DRY, M_HYST);

  bool anyAlert = false;
  for (auto& a : alerts) anyAlert |= a.on;
  digitalWrite(PIN_LED, anyAlert ? HIGH : LOW);

  if (millis() - lastUpload >= UPLOAD_EVERY_MS || lastUpload == 0) {
    connectWiFi();
    if (uploadThingSpeak(n, p, k, m)) lastUpload = millis();
  }
  delay(2000);
}
