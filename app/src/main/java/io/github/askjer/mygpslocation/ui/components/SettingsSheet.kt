package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.MockConfig
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    config: MockConfig,
    photonTestStatus: String?,
    isTestingPhoton: Boolean,
    onSaveConfig: (MockConfig) -> Unit,
    onTestPhotonUrl: (String) -> Unit,
    onOpenDeveloperGuide: () -> Unit,
    onOpenLicenses: () -> Unit,
    onDismiss: () -> Unit
) {
    var altitudeText by remember(config.altitudeMeters) {
        mutableStateOf(String.format(Locale.US, "%.1f", config.altitudeMeters))
    }
    var accuracy by remember(config.accuracyMeters) { mutableFloatStateOf(config.accuracyMeters) }
    var intervalMs by remember(config.updateIntervalMs) {
        mutableFloatStateOf(config.updateIntervalMs.toFloat())
    }
    var jitterRadius by remember(config.jitterRadiusMeters) {
        mutableFloatStateOf(config.jitterRadiusMeters)
    }
    var mockNetwork by remember(config.mockNetworkProvider) {
        mutableStateOf(config.mockNetworkProvider)
    }
    var mapStyleId by remember(config.mapStyleId) { mutableStateOf(config.mapStyleId) }
    var photonUrl by remember(config.photonBaseUrl) { mutableStateOf(config.photonBaseUrl) }

    val photonUrlValid = MockConfig.isValidPhotonUrl(photonUrl)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "GPS & Map Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            // --- Advanced GPS Controls ---
            Text(
                text = "Advanced GPS Emulation",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                value = altitudeText,
                onValueChange = { altitudeText = it },
                label = { Text("Altitude (meters above sea level)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reported Accuracy", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = String.format(Locale.US, "%.1f m", accuracy),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Slider(
                    value = accuracy,
                    onValueChange = { accuracy = it },
                    valueRange = 1f..50f
                )
            }

            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Update Interval", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${intervalMs.roundToInt()} ms",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Slider(
                    value = intervalMs,
                    onValueChange = { intervalMs = it },
                    valueRange = 250f..5000f,
                    steps = 18
                )
            }

            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Subtle GPS Drift / Jitter", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (jitterRadius < 0.5f) {
                            "Off (exact)"
                        } else {
                            String.format(Locale.US, "±%.1f m", jitterRadius)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Slider(
                    value = jitterRadius,
                    onValueChange = { jitterRadius = if (it < 0.5f) 0f else it },
                    valueRange = 0f..MockConfig.MAX_JITTER_RADIUS_METERS
                )
                Text(
                    text = "Adds small random satellite noise around your chosen coordinates for more natural movement readings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Also mock Network / Fused providers",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Helps apps that read coarse or fused locations use your emulated fix.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = mockNetwork,
                    onCheckedChange = { mockNetwork = it }
                )
            }

            HorizontalDivider()

            // --- Street Map Style (OpenFreeMap) ---
            Text(
                text = "OpenFreeMap Street Style",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MapStyleOption.entries.forEach { option ->
                    FilterChip(
                        selected = mapStyleId == option.id,
                        onClick = { mapStyleId = option.id },
                        label = { Text(option.displayName) }
                    )
                }
            }

            HorizontalDivider()

            // --- Configurable Photon Geocoder URL ---
            Text(
                text = "Photon Address Search Server",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedTextField(
                value = photonUrl,
                onValueChange = { photonUrl = it },
                label = { Text("Photon Base URL") },
                supportingText = {
                    Text(
                        text = if (!photonUrlValid) {
                            "Use a valid https:// server URL (or http://localhost for local dev)."
                        } else {
                            "Defaults to Komoot's public Photon instance. Swap to your own self-hosted Photon server anytime."
                        }
                    )
                },
                isError = !photonUrlValid,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestPhotonUrl(photonUrl) },
                    enabled = photonUrlValid && !isTestingPhoton
                ) {
                    if (isTestingPhoton) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Test Server")
                }

                TextButton(
                    onClick = { photonUrl = MockConfig.DEFAULT_PHOTON_BASE_URL }
                ) {
                    Text("Reset Default")
                }
            }

            if (!photonTestStatus.isNullOrBlank()) {
                Text(
                    text = photonTestStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider()

            // --- Shortcuts & Licenses ---
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenDeveloperGuide()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeveloperMode,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dev Setup")
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenLicenses()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Gavel,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Licenses")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val parsedAltitude = altitudeText.trim().toDoubleOrNull()
                        ?: config.altitudeMeters
                    val updated = MockConfig(
                        altitudeMeters = parsedAltitude.coerceIn(-500.0, 20_000.0),
                        accuracyMeters = accuracy,
                        updateIntervalMs = intervalMs.roundToLong(),
                        jitterRadiusMeters = jitterRadius,
                        mockNetworkProvider = mockNetwork,
                        photonBaseUrl = if (photonUrlValid) {
                            photonUrl.trim().trimEnd('/')
                        } else {
                            config.photonBaseUrl
                        },
                        mapStyleId = mapStyleId
                    )
                    onSaveConfig(updated)
                    onDismiss()
                },
                enabled = photonUrlValid,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Settings")
            }
        }
    }
}
