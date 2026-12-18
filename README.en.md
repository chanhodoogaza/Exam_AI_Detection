<p align="center">
  <img src="docs/assets/banner.png" alt="Exam AI Detection — find AI glasses and hidden cameras in an exam room with one phone" width="100%">
</p>

<p align="center">
  <b><a href="https://chanhodoogaza.github.io/Exam_AI_Detection/">📥 Download page</a></b>
  &nbsp;·&nbsp;
  <a href="https://github.com/chanhodoogaza/Exam_AI_Detection/releases/latest/download/exam-ai-detection.apk">Direct APK</a>
  &nbsp;·&nbsp;
  <a href="README.md">한국어</a>
</p>

---

**Exam AI Detection** (전파 감독) is an Android app that helps exam invigilators find hidden wireless devices with **a single smartphone**.
After students hand in their phones, the app records a **baseline** of the empty room, flags any emitter that was not there before, and lets you **walk to the source** by signal strength.

- **One phone, zero cost** — no extra hardware, no root, no server.
- **Receive-only** — it never transmits, jams or deauthenticates.
- **No INTERNET permission** — the app cannot send data anywhere.
- **Radio-generic** — not tied to one product: hidden phones, hotspots, Wi-Fi spy cameras, smartwatches and AI smart glasses.

The UI is in Korean (English UI is on the roadmap).

## Screens

<p align="center"><img src="docs/assets/screens.png" alt="Monitor, Signals and Log screens" width="100%"></p>

<sub>Wi-Fi names and device IDs in the screenshots are masked for privacy.</sub>

## How it works

1. **Baseline** — listen to the empty room for 60 s. Randomised MAC addresses are linked by an advertisement fingerprint.
2. **Monitor** — continuous BLE scanning, Wi-Fi scans every 10 s, Bluetooth Classic discovery every 60 s.
3. **Score** — new emitters are scored by rules R1–R5 (phone-class signal, new hotspot/Wi-Fi Direct/hidden SSID, known phone getting ≥10 dB stronger, strong for >15 s, new Classic device; plus smart-glasses vendor IDs). Weak signals that may come from outside the room are halved. ≥40 = caution, ≥70 = alert.
Since v0.2.0: random-looking Wi-Fi addresses that share their middle bytes or SSID with a router in the same scan are treated as the router's guest/mesh networks, not hotspots, and printer `DIRECT-` networks are told apart; the rest are shown as "maybe a hotspot" (+40) instead of a sure hotspot. The **AI glasses leads** filter on the Signals tab lists glasses-vendor signals (high), new wearables and audio devices after the baseline (medium) and unidentified new Bluetooth devices (low). If Bluetooth or location is turned off, the status turns to a red **"Monitoring stopped"** instead of looking all clear.

4. **Locate** — tap a signal and walk; the gauge and beeps follow signal strength. A seat map narrows it to a few seats.

## What it can and cannot catch

A stock phone can only hear what devices **broadcast** (BLE advertisements, Wi-Fi beacons). It **cannot** see traffic between already-connected devices, or LTE/5G.

| ✅ Catches well | ❌ Hard by design |
| --- | --- |
| A hidden **iPhone** (keeps advertising while Bluetooth is on) | A camera that only **records to an SD card** (no radio at all) |
| A **button camera streaming over Wi-Fi / a hotspot** (beacons ~10×/s) | **Android phone + AI glasses** connected over Bluetooth and quiet |
| **AI glasses without their phone** (often advertise to reconnect) *(field data wanted)* | **LTE/5G** calls and data |

### Phones joined to a Wi-Fi network are invisible

A Wi-Fi scan shows whoever **creates** a network (routers, hotspots, cameras). A phone that has merely **joined** the classroom or school Wi-Fi broadcasts no name and does not appear; it shows up only through Bluetooth, if that is on. **Turn off or block the classroom/school Wi-Fi during the exam** — a phone then has to use LTE or start a hotspot, and hotspots are visible. If you cannot, do not read an empty Wi-Fi list as "no phones".

> This is an **aid** for the invigilator. Never conclude cheating from radio signals alone — always confirm visually.

Please share real-device results via a [detection report](https://github.com/chanhodoogaza/Exam_AI_Detection/issues/new?template=detection_report.yml).

## Build

```bash
./gradlew :app:assembleDebug
```

JDK 17 and Android SDK 35. Dependencies are verified against SHA-256 checksums in `gradle/verification-metadata.xml`.
Release signing reads `keystore.properties` from outside version control.

## Credits

Written from scratch, reusing **data and ideas** from
[RFSentinel](https://github.com/CIS-C0/RFSentinel) (vendor tables, GPL-3.0),
[continuity](https://github.com/furiousMAC/continuity),
[AirGuard](https://github.com/seemoo-lab/AirGuard),
[Flock-You-Android](https://github.com/MaxwellDPS/Flock-You-Android),
[WiFiAnalyzer](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer),
[WiGLE](https://github.com/wiglenet/wigle-wifi-wardriving),
[yj_nearbyglasses](https://github.com/yjeanrenaud/yj_nearbyglasses) and
[LAPD](https://github.com/frizensami/lapd).
Each was audited first: see [docs/security-audit.md](docs/security-audit.md).

## License

[GPL-3.0](LICENSE)
