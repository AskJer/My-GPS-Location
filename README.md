# My GPS Location

[![Latest Release](https://img.shields.io/github/v/release/AskJer/My-GPS-Location?label=Download%20APK)](https://github.com/AskJer/My-GPS-Location/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![100% FOSS](https://img.shields.io/badge/100%25-FOSS-brightgreen.svg)](THIRD_PARTY_LICENSES.md)

**Full Control Over Your Android's GPS Capabilities**

My GPS Location is a **100% Free and Open Source (FOSS)** Android application for intentionally emulating your device's GPS coordinates — built with zero proprietary SDKs, zero Google Play Services dependencies, zero ads, and zero trackers.

---

## Download & Install

Download the latest signed APK directly from **[GitHub Releases](https://github.com/AskJer/My-GPS-Location/releases/latest)**:

* **`My-GPS-Location-vX.Y.Z-arm64-v8a.apk`** *(Recommended)* — Compact build for virtually all modern 64-bit Android phones.
* **`My-GPS-Location-vX.Y.Z-armeabi-v7a.apk`** — For older 32-bit ARM Android devices.
* **`My-GPS-Location-vX.Y.Z-x86_64.apk`** — For x86_64 emulators / Chromebooks.
* **`My-GPS-Location-vX.Y.Z-universal.apk`** — Universal APK containing all CPU architectures if you are unsure which one your device uses.
* **`SHA256SUMS.txt`** — Verify your download's SHA-256 checksum before installing.

---

## Features

* **100% FOSS Vector Street Map:** Smooth vector street maps powered by [MapLibre Native](https://github.com/maplibre/maplibre-native) (Vulkan + OpenGL ES runtime fallback) and free [OpenFreeMap](https://openfreemap.org) vector styles (*Liberty*, *Bright*, and *Positron*) built on OpenStreetMap data.
* **Centers on Your Current Location by Default:** When no mock location is active, the map automatically centers on your Android device's real current location using AOSP `LocationManager`. Test providers are only registered while actively mocking and cleanly removed as soon as you stop.
* **Photon Address Lookup & Reverse Geocoding:**
  * Search-as-you-type autocomplete powered by [Photon](https://github.com/komoot/photon) (with debouncing, local LRU caching, and map-center location bias).
  * Direct coordinate input support (e.g., `37.7749, -122.4194`).
  * Tap anywhere or pan the center crosshair to automatically reverse-geocode the street address.
  * Configurable Photon server URL in **Settings** (with a one-tap **Test Server** check) so you can point the app to your own self-hosted Photon instance at any time.
* **Guided Developer Options Setup:** Automatically detects whether Developer options are enabled and whether **My GPS Location** is selected as your mock location app, with step-by-step instructions and direct Settings shortcuts.
* **GPS Path Tracking & Tracking Logs:** Record your GPS path in real time via a dedicated foreground service (with live distance/points HUD and a coral path drawn live on the street map). View completed tracking logs with a fitted path map, trip statistics, editable notes, one-tap replay as a GPX mock route, and self-contained HTML export.
* **Location Tagging with Notes, Photos & Custom Map Zoom:** Tag any precise coordinate (or snap to your live GPS fix) with a title, multi-line notes, and camera or gallery photos (auto-rotated via EXIF). Prompts you to choose and preview the exact map zoom level when saving, renders a centered map inside each record, and shows purple tag pins on the main map.
* **Self-Contained Single-File HTML Export:** Export or share any Tracking Log or Location Record as a single offline `.html` file with the OpenFreeMap map snapshot (or offline vector SVG fallback), embedded base64 photos with interactive lightbox (preserving original camera EXIF while writing `GPSLatitude`/`GPSLongitude`, `GPSAltitude`, UTC `GPSDateStamp`/`GPSTimeStamp`, `Software`, `ImageDescription`, and `UserComment` so images saved from any browser stay fully geotagged), and one-click client-side `.gpx` download for tracking logs.
* **Virtual GPS Joystick Mode:** Toggle an on-screen tactile compass joystick to smoothly walk, run, bike, or drive in any direction in real time with realistic compass bearing and speed telemetry.
* **GPX Route Import & Playback:** Import standard `.gpx` files (tracks, routes, or waypoints) using Android's system file picker (no storage permissions required) or generate a Demo Loop anywhere on the map. Draws the route polyline on the street map and plays along it smoothly with interpolated coordinates, bearing, speed, elevation, pause/resume, and optional continuous looping.
* **Saved Favorites & Recent History:** Bookmark named locations and revisit recent searches or emulated coordinates.
* **Advanced GPS Emulation Controls:** Configure reported altitude, horizontal/vertical accuracy, update interval, optional subtle GPS drift/jitter, and optional Network/Fused provider emulation alongside GPS.
* **Foreground Service with Quick Stop:** Runs as a standard Android `location` foreground service with a persistent notification and one-tap **Stop** button to immediately restore real GPS.

---

## Android Setup (Required by Android)

Android strictly requires users to intentionally allow mock location emulation:

1. **Enable Developer options** (if not already enabled):
   * Open Android **Settings → About phone** and tap **Build number** 7 times.
2. **Select My GPS Location as the mock location app**:
   * Open **Settings → System → Developer options → Select mock location app** and select **My GPS Location**.
3. **Grant Location permission** when prompted so the app can center on your current location by default and run the Android `location` foreground service.

The app checks this setup automatically and guides you straight to the right Settings screen whenever needed.

---

## Tech Stack (100% FOSS)

* **Language & UI:** Kotlin, Jetpack Compose, Material 3
* **Map Engine:** MapLibre Native Android (`org.maplibre.gl:android-sdk-vulkan-opengl`)
* **Map Tiles:** OpenFreeMap (`https://tiles.openfreemap.org/styles/{liberty,bright,positron}`)
* **Geocoding:** Photon (`/api` and `/reverse`), configurable endpoint
* **Persistence:** AndroidX DataStore Preferences + Kotlinx Serialization
* **Networking:** OkHttp (with custom app `User-Agent` header for both OpenFreeMap and Photon)
* **Location API:** Standard Android AOSP `LocationManager` (no Play Services)

---

## Building from Source

### Prerequisites
* JDK 17+ (tested with OpenJDK 25)
* Android SDK with Platform 37.1 (`compileSdk = 37.1`, `targetSdk = 36`, `minSdk = 24`)

### Build & Test Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build compact per-ABI split APKs + universal APK (for GitHub Releases)
./gradlew assembleRelease -PenableAbiSplits=true

# Build Play Store Android App Bundle (.aab)
./gradlew bundleRelease
```

### Signed Play Store & GitHub Release Builds
Release signing is loaded automatically when a local gitignored `keystore.properties` file is present in the project root (open-source builds without `keystore.properties` continue to produce unsigned release builds cleanly):

1. Generate an upload keystore (keep it backed up and **never** commit it):
   ```bash
   keytool -genkeypair -v -keystore my-gps-location-upload.jks \
     -keyalg RSA -keysize 4096 -validity 10000 -alias upload
   ```
2. Copy `keystore.properties.example` to `keystore.properties` and enter your keystore path, alias, and passwords.
3. Run `./gradlew assembleRelease -PenableAbiSplits=true` (for GitHub Releases APKs) or `./gradlew bundleRelease` (for Google Play Console `.aab`).

For automated GitHub Actions tag releases (`.github/workflows/android-ci-release.yml`), optionally add four repository secrets under **Settings → Secrets and variables → Actions**:
* `KEYSTORE_BASE64` (`base64 -w 0 my-gps-location-upload.jks`)
* `KEYSTORE_PASSWORD`
* `KEY_ALIAS`
* `KEY_PASSWORD`

---

## Self-Hosting Photon (Recommended for High-Volume Production)

By default, My GPS Location queries Komoot's public fair-use Photon server (`https://photon.komoot.io`) with debouncing and client-side caching. For high-traffic deployments or private offline networks, you can self-host [komoot/photon](https://github.com/komoot/photon) via Docker and enter your server's `https://` URL under **Settings → Photon Base URL**.

---

## License & Attributions

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).

All third-party libraries, OpenStreetMap (`© OpenStreetMap contributors`, ODbL 1.0), OpenFreeMap, MapLibre (BSD 2-Clause), and Photon (Apache 2.0) licenses and attributions are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) and viewable inside the app under **Settings → Licenses** or by tapping the map's attribution badge.
