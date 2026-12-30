# Privacy Policy — My GPS Location

**Effective Date:** December 30, 2026  
**Application ID:** `io.github.askjer.mygpslocation`  
**License:** GNU General Public License v3.0 (GPL-3.0)  
**Source Code:** https://github.com/AskJer/My-GPS-Location

---

## Summary

**My GPS Location** is a **100% Free and Open Source (FOSS)** Android application.  
We **do not collect, store, track, sell, or share** your personal data, location history, photos, notes, or device identifiers.

* **Zero analytics or telemetry SDKs**
* **Zero advertisements**
* **Zero Google Play Services or proprietary tracking libraries**
* **Zero accounts, logins, or cloud servers operated by the developer**

---

## Data Stored on Your Device

All data you create inside My GPS Location is stored **locally on your Android device** inside the app's private storage:

* **Settings & Preferences:** Altitude, accuracy, update interval, map style, coordinate format, favorites, recents, and last mocked location target (stored via AndroidX DataStore).
* **Location Tag Records & Photos:** Titles, notes, coordinates, chosen map zoom level, map snapshots, and camera/gallery photos attached to location tags or track waypoints.
* **GPS Tracking Logs:** Recorded GPS track points, elevation/speed telemetry, waypoints, and trip notes.
* **Offline Map Packs:** Vector street map tiles explicitly downloaded by you via MapLibre's local `OfflineManager`.

Nothing stored in the app is uploaded automatically. Files only leave your device when **you explicitly choose** to export or share an HTML report, GPX/KML/GeoJSON file, `geo:` coordinate link, or local `.zip` backup using Android's system file picker or share sheet.

---

## Direct Third-Party Open Infrastructure Requests

Because My GPS Location provides interactive street maps, address search, and optional road-snapped route drawing using open infrastructure, your device connects directly to the following third-party services **only when you use the corresponding feature**:

1. **OpenFreeMap (`https://tiles.openfreemap.org`)** — Downloads OpenStreetMap-based vector street map tiles and map styles (including when you download offline map regions).
2. **Photon Geocoder (default `https://photon.komoot.io`, configurable in Settings)** — Sends search queries and coordinates when you search for an address or tap/pan the map for reverse geocoding. You may change this endpoint to your own self-hosted Photon instance at any time under **Settings → Photon Base URL**.
3. **OSRM Public Router (`https://router.project-osrm.org`) — Optional Only** — Only contacted if you explicitly tap **Snap Roads** while drawing a custom route on the map.

Each request uses a transparent open-source `User-Agent` header identifying the app version and repository URL, with no user IDs, device IDs, or advertising identifiers. Please consult the respective third-party operators' policies regarding standard web server IP logging.

---

## Android Permissions Explained

My GPS Location requests only the permissions required for the features you choose to use:

| Permission | Purpose |
| :--- | :--- |
| **Precise & Approximate Location** (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`) | Centers the street map on your real location by default when no mock location is active, records GPS tracks when you tap **Track GPS**, and is required by Android to run the `location` foreground service for mock GPS emulation. |
| **Mock Location** (`ACCESS_MOCK_LOCATION`) | Used strictly when you intentionally enable Android Developer options and select **My GPS Location** as your device's mock location app. |
| **Foreground Service & Notifications** (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`) | Keeps active GPS emulation or active GPS track recording running reliably with a visible status notification and quick Stop / Pause controls. |
| **Internet & Network State** (`INTERNET`, `ACCESS_NETWORK_STATE`) | Loads OpenFreeMap vector tiles, Photon search results, offline map packs, and optional OSRM road snapping. |
| **Display Over Other Apps** (`SYSTEM_ALERT_WINDOW`) — *Optional* | Requested only if you explicitly tap the pop-out button to use the system-wide Floating Joystick overlay over other apps. |

No broad external storage permissions are requested; camera captures, gallery picks, GPX imports, exports, and ZIP backups use Android's standard scoped `FileProvider` and Storage Access Framework pickers.

---

## Deleting Your Data

You can delete individual location tags, tracking logs, favorites, recents, and offline map packs directly inside the app at any time, or clear all locally stored data by uninstalling the app or clearing app storage in Android Settings.

---

## Contact & Transparency

Because My GPS Location is open source, anyone can inspect the complete source code at:  
https://github.com/AskJer/My-GPS-Location

For questions or privacy inquiries, please open an issue on the GitHub repository.
