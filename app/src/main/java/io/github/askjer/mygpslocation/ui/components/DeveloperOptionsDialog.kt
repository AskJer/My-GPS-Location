package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.location.MockSetupStatus

@Composable
fun DeveloperOptionsDialog(
    setupStatus: MockSetupStatus,
    onOpenSettings: () -> Unit,
    onRecheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val devOptionsDisabled = setupStatus == MockSetupStatus.DEVELOPER_OPTIONS_DISABLED

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeveloperMode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (devOptionsDisabled) {
                    "Enable Developer Options"
                } else {
                    "Select Mock Location App"
                }
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Android requires you to intentionally allow GPS emulation in Developer options before any app can provide mock coordinates.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (devOptionsDisabled) {
                            SetupStepRow(
                                number = "1",
                                text = "Tap \"Open About Phone\" below, find \"Build number\", and tap it 7 times to unlock Developer options."
                            )
                            SetupStepRow(
                                number = "2",
                                text = "Open System → Developer options and scroll to \"Select mock location app\"."
                            )
                            SetupStepRow(
                                number = "3",
                                text = "Choose \"My GPS Location\", then return here."
                            )
                        } else {
                            SetupStepRow(
                                number = "1",
                                text = "Tap \"Open Developer Options\" below."
                            )
                            SetupStepRow(
                                number = "2",
                                text = "Scroll to \"Select mock location app\"."
                            )
                            SetupStepRow(
                                number = "3",
                                text = "Choose \"My GPS Location\", then return here and tap Start."
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Status updates automatically when you return to this app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (devOptionsDisabled) {
                        "Open About Phone"
                    } else {
                        "Open Developer Options"
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onRecheck,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("Re-check", maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }
        }
    )
}

@Composable
private fun SetupStepRow(
    number: String,
    text: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$number.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
