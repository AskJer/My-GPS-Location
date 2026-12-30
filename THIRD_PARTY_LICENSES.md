# Third-Party Licenses & Attributions

**My GPS Location** is licensed under the **GNU General Public License v3.0 (GPL-3.0)** (see [LICENSE](LICENSE)).

This application is 100% Free and Open Source Software (FOSS) with zero proprietary SDKs or Google Play Services dependencies. In full compliance with upstream licenses, all third-party libraries, map data, and services used by this project are listed below with their respective licenses and attributions.

---

## Map Data & Open Geospatial Services

### OpenStreetMap Data
* **Attribution:** © OpenStreetMap contributors
* **License:** Open Database License (ODbL) 1.0
* **Website / Copyright:** https://www.openstreetmap.org/copyright
* **Usage:** Street map geometry, labels, routing network, and address/place geocoding data.

### OpenFreeMap
* **License:** MIT License (code & styles) / OpenStreetMap ODbL (underlying map data)
* **Website:** https://openfreemap.org
* **Repository:** https://github.com/hyperknot/openfreemap
* **Usage:** Free vector tile styles (`liberty`, `bright`, `positron`, `dark`, `fiord`) and offline map region tiles rendered via MapLibre Native.

### Photon (by Komoot)
* **License:** Apache License 2.0 (software) / OpenStreetMap ODbL (data)
* **Repository:** https://github.com/komoot/photon
* **Default Public Instance:** https://photon.komoot.io (configurable in app Settings to any self-hosted Photon server)
* **Usage:** Forward geocoding (search-as-you-type autocomplete) and reverse geocoding (`/reverse`).

### OSRM (Open Source Routing Machine)
* **License:** BSD 2-Clause License (software) / OpenStreetMap ODbL (data)
* **Repository:** https://github.com/Project-OSRM/osrm-backend
* **Default Public Instance:** https://router.project-osrm.org (only invoked when the user explicitly taps *Snap Roads* while drawing a custom route)
* **Usage:** Optional road-snapping of user-drawn map waypoints onto OpenStreetMap streets.

---

## Software Libraries

All bundled software dependencies use permissive licenses (BSD 2-Clause, Apache 2.0, EPL 1.0 for test-only JUnit) that are compatible with GPL-3.0.

| Component | Artifact | License | Source / Link |
| :--- | :--- | :--- | :--- |
| **MapLibre Native for Android** | `org.maplibre.gl:android-sdk-vulkan-opengl` | BSD 2-Clause | https://github.com/maplibre/maplibre-native |
| **OkHttp** | `com.squareup.okhttp3:okhttp` | Apache-2.0 | https://github.com/square/okhttp |
| **Kotlin Standard Library & Coroutines** | `org.jetbrains.kotlinx:kotlinx-coroutines-android` | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| **Kotlinx Serialization** | `org.jetbrains.kotlinx:kotlinx-serialization-json` | Apache-2.0 | https://github.com/Kotlin/kotlinx.serialization |
| **AndroidX Core KTX** | `androidx.core:core-ktx` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| **AndroidX Activity Compose** | `androidx.activity:activity-compose` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| **AndroidX Lifecycle** | `androidx.lifecycle:lifecycle-*` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| **AndroidX Jetpack Compose & Material 3** | `androidx.compose:*` | Apache-2.0 | https://developer.android.com/jetpack/compose |
| **AndroidX DataStore** | `androidx.datastore:datastore-preferences` | Apache-2.0 | https://developer.android.com/topic/libraries/architecture/datastore |
| **AndroidX ExifInterface** | `androidx.exifinterface:exifinterface` | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/exifinterface |
| **JUnit 4** *(unit tests only, not packaged in APK)* | `junit:junit` | EPL-1.0 | https://junit.org/junit4/ |

---

## Upstream License Notices

### BSD 2-Clause License (MapLibre Native, OSRM)
Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:
1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.

### Apache License 2.0 (AndroidX, Kotlin, OkHttp, Photon)
Licensed under the Apache License, Version 2.0 (the "License"); you may not use these components except in compliance with the License. You may obtain a copy of the License at:
https://www.apache.org/licenses/LICENSE-2.0

### Open Database License (ODbL 1.0)
Map, routing, and geocoding data are provided by © OpenStreetMap contributors and made available under the Open Database License:
https://opendatacommons.org/licenses/odbl/1-0/
