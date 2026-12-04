## Mann Kaval: Edge-based soil fertility and irrigation alerts for farmers
An IoT system that measures soil moisture and N, P, K on an ESP32, decides alerts at the edge, and sends an SMS to the farmer's phone, with a companion Android app (Mann Kaval) for live readings, trends and the alert log.

## About
<!--Detailed Description about the project-->
Many farms still irrigate and apply fertilizer on fixed schedules, and soil deficiencies are found late because lab soil tests are slow and costly. Mann Kaval ("soil guard" in Tamil) monitors soil moisture, nitrogen, phosphorus and potassium continuously and checks the readings on an ESP32 at the edge, against crop-specific limits with hysteresis. When a value crosses its limit, the farmer gets an SMS on any basic phone, so the alert works without a smartphone or internet. Readings are also logged to ThingSpeak, and the Mann Kaval Android app shows live data, trends and the alert log to family members, agricultural officers and researchers. In the current simulation stage, the ESP32 runs in Wokwi and the app sends the SMS from the phone's SIM; in the deployed system a GSM module on the ESP32 sends it.

## Features
<!--List the features of the project as shown below-->
- Edge decision on the ESP32: median filter, crop-specific limits, hysteresis, at most one SMS per problem per 24 hours.
- SMS alerts in English or Tamil to a registered phone number, readable on any basic phone.
- Cloud logging to ThingSpeak (7 fields) every 20 seconds over HTTPS.
- Android app: live readings, trend charts, alert log, crop and limit settings, ESP32 config export.
- Built-in NPK sensor simulation in the app, plus a Wokwi ESP32 project and a web simulator.
- Planned: TinyML model on the ESP32 and pump relay control.

## Requirements
<!--List the requirements of the project as shown below-->
* Simulation: Wokwi (ESP32 DevKit C v4, Arduino core), free browser account.
* Hardware (deployment): ESP32 DevKit, capacitive soil moisture sensor, RS485 NPK sensor with MAX485 module, A7670C 4G GSM module with SIM, 12 V battery or solar supply, buck converters, IP65 enclosure.
* Cloud: ThingSpeak free account (channel with 7 fields, write and read API keys).
* Mobile app: Android 8.0 or later; built with Android Studio, Gradle 8.9, Android Gradle Plugin 8.5.2, JDK 17 to 21.
* App technology: HTML, CSS and JavaScript in an Android WebView (Java host, WebViewAssetLoader, SmsManager).
* Version control: Git and GitHub.

## System Architecture
<!--Embed the system architecture diagram as shown below-->
![System architecture](img/architecture.png)

Design diagrams: [use case](img/usecase.png), [class](img/class.png), [object](img/object.png), [sequence](img/sequence.png), [activity (edge alert logic)](img/activity.png).

## Repository layout
```
code/wokwi/        ESP32 sketch.ino and diagram.json (Wokwi project)
code/android/      Mann Kaval Android app (Android Studio project) and MannKaval-v1.2.apk
code/simulator/    Web NPK simulator that writes readings to ThingSpeak
img/               Design diagrams and output screenshots
```

## How to run
1. Wokwi: open a new ESP32 project, paste `code/wokwi/sketch.ino` and `diagram.json`, set your ThingSpeak write key, press Play.
2. ThingSpeak: field1 moisture, field2 N, field3 P, field4 K, field5 pH, field6 soil temperature, field7 EC.
3. App: install `MannKaval-v1.2.apk`, Settings > Sensor data > Live, enter channel ID and read key, Connect. In the Sensor tab enter the registered number and keep "Send SMS automatically" on.
4. Move the nitrogen slider in Wokwi below 125 mg/kg. The ESP32 raises the alert and the app sends the SMS within about a minute.

## Output
<!--Embed the Output picture at respective places as shown below as shown below-->
#### Output1 - Wokwi ESP32 node
![Wokwi project](img/wokwi_project.jpg)

#### Output2 - Edge alert and upload (serial monitor)
![Serial monitor](img/wokwi_serial.jpg)

#### Output3 - ThingSpeak channel charts
![ThingSpeak](img/thingspeak_charts.jpg)

#### Output4 - Mann Kaval app: live connection, simulation and SMS log
![App live](img/app_settings_live.jpg) ![App sensor](img/app_sensor_top.jpg) ![SMS log](img/app_smslog.jpg)

Test summary: 16 test cases, 14 passed, 1 passed after fixing a defect (HTTP to HTTPS), 1 pending (end-to-end SMS on a real phone, recorded at the Review 2 demo).

## Results and Impact
<!--Give the results and impact as shown below-->
The prototype shows that soil fertility and moisture problems can be detected at the edge and reported to the farmer by SMS without depending on internet access or a smartphone. Keeping the decision on the ESP32 reduces cloud dependence and response time, while ThingSpeak and the app give supervisors a history to act on. The system supports SDG 2 (Zero Hunger), SDG 6 (water efficiency) and SDG 12 (responsible fertilizer use). Next steps are field hardware, validation of NPK readings against lab soil tests, and a TinyML model for irrigation decisions.

## Articles published / References
1. L. Jessica Effrosini and V. Savitha, "An Edge-ML-Based Crop- and Soil-Specific System for Real-Time Irrigation and Soil Fertility Management with Farmer Alerts," manuscript in preparation, Saveetha Engineering College, 2026.
2. ThingSpeak documentation, MathWorks, https://www.mathworks.com/help/thingspeak/
3. Wokwi ESP32 simulator documentation, https://docs.wokwi.com/
