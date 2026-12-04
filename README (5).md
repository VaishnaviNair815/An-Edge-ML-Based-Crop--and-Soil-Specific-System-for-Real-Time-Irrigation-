# Mann Kaval (மண் காவல்) Android app

Companion app for the IoT soil sensor project. It shows soil moisture, N/P/K, pH, EC and soil
temperature, the alert log produced by the ESP32's edge logic, and the SMS the farmer receives.
The whole app is one web page (`app/src/main/assets/www/index.html`) running inside an Android
WebView, so you can change the app by editing that single file.

## Build the APK

### Option A: Android Studio (laptop)
1. Install Android Studio (any recent version).
2. File > Open, choose this `MannKaval-Android` folder. Let Gradle sync finish (first time downloads
   the Android SDK pieces, needs internet).
3. Build > Build App Bundle(s) / APK(s) > Build APK(s).
4. Click "locate" in the popup. The file is `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: GitHub Actions (no Android Studio needed)
1. Create a new GitHub repository and upload everything in this folder, including the hidden
   `.github` folder. (If your upload skips it, open the repo's Actions tab, choose
   "set up a workflow yourself" and paste the contents of `.github/workflows/build-apk.yml`.)
2. Open the Actions tab. The "Build APK" run starts on every push (or press "Run workflow").
3. When it finishes (about 3 to 5 minutes), open the run and download the `MannKaval-apk` artifact.
   It is a zip containing `app-debug.apk`.

## Install on a phone
Copy `app-debug.apk` to the phone, open it, and allow "Install unknown apps" for your file manager
or browser when Android asks. The debug APK is signed with a debug key, which is fine for a project
demo. For the Play Store you would build a signed release instead.

## NPK sensor simulation with automatic SMS (version 1.1)
Open the **Sensor** tab:
1. Enter the registered phone number (with +91).
2. Keep "Send SMS automatically" on. Choose "After every measurement" or "Only when a value is low".
3. Pick a scenario (Normal, Low N, Low N P K, Dry soil) or move the sliders, then tap **Measure now**,
   or set "Measure automatically" to every 30 s / 1 min / 5 min.
4. The first time, Android asks for SMS permission. Tap Allow.
Each measurement is sent from this phone's SIM to the registered number and listed in the SMS log
with its status (Sent / Not sent). In Live mode, every new ThingSpeak reading is also sent as an SMS.
Normal SMS charges apply. Auto-measure runs only while the app is open.

If Android shows "Restricted setting" when you allow SMS: open App info for Mann Kaval, tap the
three-dot menu, choose "Allow restricted settings", then allow the SMS permission again.

## Connect real sensor data
1. Create a free ThingSpeak channel with 7 fields.
2. Have the ESP32 write: field1 moisture (% VWC), field2 N, field3 P, field4 K (mg/kg), field5 pH,
   field6 soil temperature (deg C), field7 EC (dS/m).
3. In the app: Settings > Sensor data > Live, enter the Channel ID (and the Read API key if the
   channel is private), then tap Connect. The app refreshes every minute.

Live data only works inside the Android app. The web preview blocks calls to other sites.

## Project layout
- `app/src/main/assets/www/index.html` : the whole app (UI, demo data, alert logic, Tamil text)
- `app/src/main/java/com/mannkaval/app/MainActivity.java` : WebView host
- `app/src/main/res/` : launcher icon, light and dark themes
- `.github/workflows/build-apk.yml` : cloud build

Requirements: minSdk 26 (Android 8.0+), targetSdk 34, Android Gradle Plugin 8.5.2, Gradle 8.9, JDK 17.
