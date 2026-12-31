package io.github.askjer.mygpslocation

import android.app.Application
import android.os.Build
import io.github.askjer.mygpslocation.data.AppPreferencesRepository
import io.github.askjer.mygpslocation.data.RecordsRepository
import io.github.askjer.mygpslocation.network.AppUserAgent
import io.github.askjer.mygpslocation.network.OsrmRouteClient
import io.github.askjer.mygpslocation.network.PhotonClient
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class MyGpsLocationApp : Application() {

    lateinit var okHttpClient: OkHttpClient
        private set

    lateinit var preferencesRepository: AppPreferencesRepository
        private set

    lateinit var recordsRepository: RecordsRepository
        private set

    lateinit var photonClient: PhotonClient
        private set

    lateinit var osrmRouteClient: OsrmRouteClient
        private set

    override fun onCreate() {
        super.onCreate()

        okHttpClient = AppUserAgent.createOkHttpClient()

        // Android 7.x (API 24-25) uses the pure Compose LegacyRasterMapView to avoid
        // Qualcomm Adreno 3xx OpenGL ES / KGSL driver crashes; skip loading MapLibre native there.
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N_MR1) {
            // MapLibre Native SDK v13 requires initialization before HttpRequestUtil or any MapView.
            MapLibre.getInstance(this)
            HttpRequestUtil.setOkHttpClient(okHttpClient)
        }

        preferencesRepository = AppPreferencesRepository(this)
        recordsRepository = RecordsRepository(this)
        photonClient = PhotonClient(okHttpClient)
        osrmRouteClient = OsrmRouteClient(okHttpClient)
    }
}
