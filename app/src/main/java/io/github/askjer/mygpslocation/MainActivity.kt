package io.github.askjer.mygpslocation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.location.DeviceLocationReader
import io.github.askjer.mygpslocation.ui.MainScreen
import io.github.askjer.mygpslocation.ui.MainViewModel
import io.github.askjer.mygpslocation.ui.theme.MyGpsLocationTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingAfterNotificationAction: (() -> Unit)? = null
    private var pendingCameraFile: File? = null
    private var pendingCameraUri: Uri? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val action = pendingAfterNotificationAction
        pendingAfterNotificationAction = null
        action?.invoke()
    }

    private val gpxDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importGpxFromUri(uri)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val file = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && uri != null) {
            viewModel.attachPhotoFromUri(uri, cleanupFile = file)
        } else {
            try {
                file?.delete()
            } catch (_: Exception) {
            }
        }
    }

    private val pickGalleryPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPhotoFromUri(uri)
        }
    }

    private val createHtmlDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            viewModel.writePendingHtmlToUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        if (!DeviceLocationReader.hasLocationPermission(this)) {
            requestLocationPermissions()
        }

        setContent {
            MyGpsLocationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onRequestLocationPermission = { requestLocationPermissions() },
                    onRequestNotificationPermissionAndRun = { action ->
                        requestNotificationsThenRun(action)
                    },
                    onPickGpxFile = {
                        gpxDocumentLauncher.launch(
                            arrayOf(
                                "application/gpx+xml",
                                "application/xml",
                                "text/xml",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    onTakeTagPhoto = { launchCameraCapture() },
                    onPickTagGalleryPhoto = { pickGalleryPhotoLauncher.launch("image/*") },
                    onSaveHtmlDocument = { suggestedName ->
                        createHtmlDocumentLauncher.launch(suggestedName)
                    },
                    onShareHtmlFile = { uri, subject ->
                        launchHtmlShareSheet(uri, subject)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemStatus()
    }

    private fun launchCameraCapture() {
        try {
            val (file, uri) = MediaStorageHelper.createCameraCaptureTarget(this)
            pendingCameraFile = file
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (_: Exception) {
            pendingCameraFile = null
            pendingCameraUri = null
        }
    }

    private fun launchHtmlShareSheet(uri: Uri, subject: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share HTML Report"))
    }

    private fun requestLocationPermissions() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun requestNotificationsThenRun(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingAfterNotificationAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }
}
