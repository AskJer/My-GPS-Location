package io.github.askjer.mygpslocation

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import io.github.askjer.mygpslocation.location.FloatingJoystickService
import io.github.askjer.mygpslocation.ui.MainScreen
import io.github.askjer.mygpslocation.ui.MainViewModel
import io.github.askjer.mygpslocation.ui.theme.MyGpsLocationTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingAfterNotificationAction: (() -> Unit)? = null
    private var pendingCameraFile: File? = null
    private var pendingCameraUri: Uri? = null
    private var lastAppliedDarkStatusBar: Boolean? = null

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
        ActivityResultContracts.CreateDocument(MainViewModel.MIME_HTML)
    ) { uri ->
        if (uri != null) viewModel.writePendingTextExportToUri(uri)
    }

    private val createGpxDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(MainViewModel.MIME_GPX)
    ) { uri ->
        if (uri != null) viewModel.writePendingTextExportToUri(uri)
    }

    private val createKmlDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(MainViewModel.MIME_KML)
    ) { uri ->
        if (uri != null) viewModel.writePendingTextExportToUri(uri)
    }

    private val createGeoJsonDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(MainViewModel.MIME_GEOJSON)
    ) { uri ->
        if (uri != null) viewModel.writePendingTextExportToUri(uri)
    }

    private val createBackupZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBackupZipToUri(uri)
    }

    private val restoreBackupZipLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.restoreBackupZipFromUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyStatusBarStyle(isDarkMap = false)

        if (!DeviceLocationReader.hasLocationPermission(this)) {
            requestLocationPermissions()
        }

        setContent {
            MyGpsLocationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onMapDarkStyleChanged = { isDarkMap ->
                        applyStatusBarStyle(isDarkMap)
                    },
                    onRequestLocationPermission = { requestLocationPermissions() },
                    onRequestNotificationPermissionAndRun = { action ->
                        requestNotificationsThenRun(action)
                    },
                    onRequestOverlayPermission = {
                        try {
                            startActivity(FloatingJoystickService.createOverlayPermissionIntent(this))
                        } catch (_: Exception) {
                        }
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
                    onTakePhoto = { launchCameraCapture() },
                    onPickGalleryPhoto = { pickGalleryPhotoLauncher.launch("image/*") },
                    onSaveDocument = { suggestedName, mimeType ->
                        when (mimeType) {
                            MainViewModel.MIME_GPX -> createGpxDocumentLauncher.launch(suggestedName)
                            MainViewModel.MIME_KML -> createKmlDocumentLauncher.launch(suggestedName)
                            MainViewModel.MIME_GEOJSON -> createGeoJsonDocumentLauncher.launch(suggestedName)
                            else -> createHtmlDocumentLauncher.launch(suggestedName)
                        }
                    },
                    onShareHtmlFile = { uri, subject ->
                        launchHtmlShareSheet(uri, subject)
                    },
                    onExportBackupZip = { suggestedName ->
                        createBackupZipLauncher.launch(suggestedName)
                    },
                    onRestoreBackupZip = {
                        restoreBackupZipLauncher.launch(
                            arrayOf("application/zip", "application/octet-stream", "*/*")
                        )
                    },
                    onCopyText = { label, text ->
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
                    },
                    onShareText = { subject, text ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Share Location"))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemStatus()
    }

    private fun applyStatusBarStyle(isDarkMap: Boolean) {
        if (lastAppliedDarkStatusBar == isDarkMap) return
        lastAppliedDarkStatusBar = isDarkMap
        val barStyle = if (isDarkMap) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle)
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
