package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.BuildConfig
import io.github.askjer.mygpslocation.network.AppUserAgent

private data class LicenseEntry(
    val name: String,
    val license: String,
    val summary: String,
    val url: String
)

private val AttributionEntries = listOf(
    LicenseEntry(
        name = "My GPS Location",
        license = "GNU General Public License v3.0 (GPL-3.0)",
        summary = "100% Free & Open Source Android GPS emulation app. Source code and full license text are available on GitHub.",
        url = AppUserAgent.REPOSITORY_URL
    ),
    LicenseEntry(
        name = "OpenStreetMap Data",
        license = "Open Database License (ODbL 1.0)",
        summary = "Map data and geocoding data © OpenStreetMap contributors.",
        url = "https://www.openstreetmap.org/copyright"
    ),
    LicenseEntry(
        name = "OpenFreeMap",
        license = "MIT / Open Infrastructure",
        summary = "Free, open-source vector map tile hosting and styles (Liberty, Bright, Positron, Dark, Fiord).",
        url = "https://openfreemap.org"
    ),
    LicenseEntry(
        name = "MapLibre Native for Android",
        license = "BSD 2-Clause License",
        summary = "Open-source native vector map rendering engine and offline tile manager for Android (Vulkan & OpenGL ES).",
        url = "https://github.com/maplibre/maplibre-native"
    ),
    LicenseEntry(
        name = "Photon (by Komoot)",
        license = "Apache License 2.0",
        summary = "Open-source OpenStreetMap geocoding and reverse-geocoding search engine.",
        url = "https://github.com/komoot/photon"
    ),
    LicenseEntry(
        name = "OSRM (Open Source Routing Machine)",
        license = "BSD 2-Clause License",
        summary = "Open-source routing engine optionally used to snap user-drawn custom routes onto OpenStreetMap roads.",
        url = "https://github.com/Project-OSRM/osrm-backend"
    ),
    LicenseEntry(
        name = "AndroidX, Jetpack Compose & Material 3",
        license = "Apache License 2.0",
        summary = "Core Android Jetpack UI, Lifecycle, Activity, DataStore, and ExifInterface libraries.",
        url = "https://developer.android.com/jetpack"
    ),
    LicenseEntry(
        name = "Kotlin, Coroutines & Kotlinx Serialization",
        license = "Apache License 2.0",
        summary = "Kotlin standard library, asynchronous coroutines, and JSON serialization.",
        url = "https://github.com/JetBrains/kotlin"
    ),
    LicenseEntry(
        name = "OkHttp",
        license = "Apache License 2.0",
        summary = "HTTP client used for Photon queries and MapLibre tile requests.",
        url = "https://github.com/square/okhttp"
    )
)

@Composable
fun LicensesDialog(
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Licenses & Attributions")
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} · 100% FOSS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AttributionEntries.forEachIndexed { index, entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = entry.license,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = entry.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = entry.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier.clickable {
                                    try {
                                        uriHandler.openUri(entry.url)
                                    } catch (_: Exception) {
                                    }
                                }
                            )
                        }
                    }
                    if (index < AttributionEntries.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
