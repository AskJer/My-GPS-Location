# My GPS Location

[![Latest Release](https://img.shields.io/github/v/release/AskJer/My-GPS-Location?label=Download%20APK)](https://github.com/AskJer/My-GPS-Location/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![100% FOSS](https://img.shields.io/badge/100%25-FOSS-brightgreen.svg)](THIRD_PARTY_LICENSES.md)

**Full Control Over Your Android's GPS Capabilities**

My GPS Location is a **100% Free and Open Source (FOSS)** Android application for intentional GPS emulation, real-time GPS tracking, field location tagging, and offline street mapping — built with zero proprietary SDKs, zero Google Play Services dependencies, zero ads, and zero trackers.

---

## Download & Install

Download the latest signed APK directly from **[GitHub Releases](https://github.com/AskJer/My-GPS-Location/releases/latest)**:

* **`My-GPS-Location-vX.Y.Z-arm64-v8a.apk`** *(Recommended)* — Compact build for virtually all modern 64-bit Android phones.
* **`My-GPS-Location-vX.Y.Z-armeabi-v7a.apk`** — For older 32-bit ARM Android devices.
* **`My-GPS-Location-vX.Y.Z-x86_64.apk`** — For x86_64 emulators / Chromebooks.
* **`My-GPS-Location-vX.Y.Z-universal.apk`** — Universal APK containing all CPU architectures if you are unsure which one your device uses.
* **`SHA256SUMS.txt`** — Verify your download's SHA-256 checksum before installing.

---

## User Manual (Illustrated Guide)

A comprehensive, screenshot-illustrated User Manual covering Android 15 setup, GPS emulation, joysticks, custom route drawing, live GPS tracking, location tagging with EXIF photos, offline maps, and local backups is available in both web and printable formats:

* **Read Online (HTML Manual):** [https://askjer.github.io/My-GPS-Location/manual.html](https://askjer.github.io/My-GPS-Location/manual.html) *(source: [`docs/manual.html`](docs/manual.html))*
* **Download Printable PDF (19 pages):** [`docs/My-GPS-Location-User-Manual.pdf`](https://github.com/AskJer/My-GPS-Location/raw/main/docs/My-GPS-Location-User-Manual.pdf) *(also attached to [GitHub Releases](https://github.com/AskJer/My-GPS-Location/releases/latest))*

---

## Features

### Vector Street Maps, Dark Styles & Offline Regions
* **100% FOSS Vector Street Map:** Smooth vector street maps powered by [MapLibre Native](https://github.com/maplibre/maplibre-native) (Vulkan + OpenGL ES runtime fallback) and free [OpenFreeMap](https://openfreemap.org) vector styles (*Liberty*, *Bright*, *Positron*, *Dark*, and *Fiord*) built on OpenStreetMap data.
* **Auto Dark Map:** Optional setting that automatically switches light map styles to OpenFreeMap *Dark* whenever Android Dark Mode is active, dynamically adjusting status bar icon contrast.
* **Offline Street Map Downloads:** Download the currently visible street map region directly to your device via MapLibre's `OfflineManager` (respecting OpenFreeMap's 3,000-tile mobile fair-use guideline) for offline field work, hiking, and GPS tracking.
* **Centers on Your Current Location by Default:** When no mock location is active, the map automatically centers on your Android device's real current location using AOSP `LocationManager`. Test providers are only registered while actively mocking and cleanly removed as soon as you stop.
* **Photon Address Lookup & Coordinate Utilities:**
  * Search-as-you-type autocomplete powered by [Photon](https://github.com/komoot/photon) (with debouncing, local LRU caching, map-center bias, and configurable self-hosted URL + **Test Server** check).
  * Direct coordinate input support (e.g., `37.7749, -122.4194`), Decimal Degrees (DD) / DMS (`37°46'29.6"N`) format switcher, one-tap Copy Coordinates, and `geo:` URI sharing.

### GPS Emulation Power Tools (Intentional Developer Options Workflow)
* **Guided Developer Options Setup:** Automatically detects whether Developer options are enabled and whether **My GPS Location** is selected as your mock location app, with step-by-step instructions and direct Settings shortcuts.
* **Virtual GPS Joystick + System-Wide Floating Overlay:** Steer mock GPS movement in-app with speed presets and live compass bearing, or pop out the optional draggable **Floating Joystick** (`SYSTEM_ALERT_WINDOW`) to steer while using other apps.
* **Android Quick Settings Tile:** Add the **Mock GPS** tile to your Android notification shade to toggle your last mocked location on or off in a single tap.
* **GPX Import, Tap-to-Draw Custom Routes & OSRM Road Snapping:** Import standard `.gpx` files, generate a demo loop, or tap directly on the street map to draw custom routes with optional 100% FOSS **OSRM** road snapping and `.gpx` export. Smooth playback supports bearing, speed, elevation, pause/resume, and looping.
* **Advanced GPS Emulation Controls:** Configure reported altitude, horizontal/vertical accuracy, update interval, subtle GPS drift/jitter, and optional Network/Fused provider emulation alongside GPS.

### Interactive Field Notebook, GPS Tracking & Exports
* **GPS Path Tracking with Pause/Resume & Mid-Track Waypoints:** Record GPS tracks in real time via a dedicated foreground service with Pause/Resume (in-app and from the notification), mid-track photo & note waypoints, Elevation & Speed profile charts, and a one-tap toggle to overlay any saved track onto the main street map.
* **Tappable Location Tags with Notes, Photos & Save-Time Map Zoom Prompt:** Tag any precise coordinate (or snap to your live GPS fix) with notes and camera/gallery photos. Prompts you to preview and lock in the exact map zoom level when saving; tap any purple tag pin directly on the main map to open its full record.
* **Self-Contained Single-File HTML + EXIF + Multi-Format Exports:**
  * Export or share any Location Record or Tracking Log as a single offline `.html` file containing the embedded OpenFreeMap map snapshot (with numbered waypoint pins), Elevation & Speed inline SVG charts, and embedded base64 photos with interactive lightbox.
  * Every stored and HTML-embedded photo preserves original camera EXIF metadata while writing tagged `GPSLatitude`/`GPSLongitude`, `GPSAltitude`, UTC `GPSDateStamp`/`GPSTimeStamp`, `Software`, `ImageDescription`, and `UserComment` so saving images from any browser keeps them fully geotagged.
  * Direct export to standard **`.gpx`**, **`.kml`**, and **`.geojson`** formats.
* **Full Local `.ZIP` Backup & Restore:** Back up and restore all settings, favorites, recents, location tags, tracking logs, photos, and map snapshots in a single local `.zip` archive — zero cloud required.

---

## Android Setup (Required by Android)

Android strictly requires users to intentionally allow mock location emulation:

1. **Enable Developer options** (if not already enabled):
   * Open Android **Settings → About phone** and tap **Build number** 7 times.
2. **Select My GPS Location as the mock location app**:
   * Open **Settings → System → Developer options → Select mock location app** and select **My GPS Location**.
3. **Grant Location permission** when prompted so the app can center on your current location by default, record GPS tracks, and run the Android `location` foreground service.

The app checks this setup automatically and guides you straight to the right Settings screen whenever needed.

---

## Tech Stack (100% FOSS)

* **Language & UI:** Kotlin, Jetpack Compose, Material 3
* **Map Engine & Offline Tiles:** MapLibre Native Android (`org.maplibre.gl:android-sdk-vulkan-opengl`)
* **Map Tiles:** OpenFreeMap (`https://tiles.openfreemap.org/styles/{liberty,bright,positron,dark,fiord}`)
* **Geocoding:** Photon (`/api` and `/reverse`), configurable endpoint
* **Optional Road Snapping:** OSRM (`https://router.project-osrm.org`, only invoked when user taps *Snap Roads*)
* **Persistence & Media:** AndroidX DataStore Preferences, Kotlinx Serialization, AndroidX ExifInterface
* **Networking:** OkHttp (with custom app `User-Agent` header)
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

## Privacy, License & Attributions

* **Privacy Policy:** Zero telemetry, zero ads, local-only data — see [PRIVACY.md](PRIVACY.md).
* **License:** Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
* **Third-Party Notices:** All third-party libraries, OpenStreetMap (`© OpenStreetMap contributors`, ODbL 1.0), OpenFreeMap, MapLibre (BSD 2-Clause), Photon (Apache 2.0), and OSRM (BSD 2-Clause) licenses and attributions are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) and viewable inside the app under **Settings → Licenses** or by tapping the map's attribution badge.
* **Store Metadata:** Google Play & F-Droid compatible Fastlane listings live under `fastlane/metadata/android/en-US/`.
