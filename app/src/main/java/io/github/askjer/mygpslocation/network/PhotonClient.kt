package io.github.askjer.mygpslocation.network

import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.GeocodingResult
import io.github.askjer.mygpslocation.model.MockConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale

class PhotonClient(
    private val okHttpClient: OkHttpClient
) {
    private data class CacheEntry<T>(
        val value: T,
        val cachedAtMs: Long
    )

    private val searchCache = object : LinkedHashMap<String, CacheEntry<List<GeocodingResult>>>(
        CACHE_MAX_SIZE,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, CacheEntry<List<GeocodingResult>>>?
        ): Boolean = size > CACHE_MAX_SIZE
    }

    private val reverseCache = object : LinkedHashMap<String, CacheEntry<GeocodingResult?>>(
        CACHE_MAX_SIZE,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, CacheEntry<GeocodingResult?>>?
        ): Boolean = size > CACHE_MAX_SIZE
    }

    suspend fun search(
        query: String,
        baseUrl: String = MockConfig.DEFAULT_PHOTON_BASE_URL,
        biasCenter: GeoPoint? = null,
        limit: Int = 6
    ): Result<List<GeocodingResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        // Direct coordinate entry (e.g., "37.7749, -122.4194") requires no network call.
        GeoPoint.parseCoordinates(trimmed)?.let { directPoint ->
            val coordLabel = directPoint.formatCoordinates(5)
            return@withContext Result.success(
                listOf(
                    GeocodingResult(
                        displayName = coordLabel,
                        subtitle = "Direct coordinates",
                        point = directPoint,
                        fullAddress = coordLabel
                    )
                )
            )
        }

        val normalizedBase = normalizeBaseUrl(baseUrl)
        val lang = supportedPhotonLanguage()
        val biasKey = biasCenter?.let {
            String.format(Locale.US, "%.2f,%.2f", it.latitude, it.longitude)
        } ?: "none"
        val cacheKey = "$normalizedBase|${trimmed.lowercase(Locale.US)}|$biasKey|$limit|${lang.orEmpty()}"

        getCachedSearch(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }

        val urlBuilder = "$normalizedBase/api".toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid Photon URL"))

        urlBuilder.addQueryParameter("q", trimmed)
        urlBuilder.addQueryParameter("limit", limit.coerceIn(1, 15).toString())
        if (biasCenter != null && biasCenter.isValid()) {
            urlBuilder.addQueryParameter("lat", String.format(Locale.US, "%.4f", biasCenter.latitude))
            urlBuilder.addQueryParameter("lon", String.format(Locale.US, "%.4f", biasCenter.longitude))
        }
        if (lang != null) {
            urlBuilder.addQueryParameter("lang", lang)
        }

        executeRequest(urlBuilder.build().toString()).map { body ->
            val parsed = PhotonParser.parseFeatureCollection(body)
            putCachedSearch(cacheKey, parsed)
            parsed
        }
    }

    suspend fun reverse(
        point: GeoPoint,
        baseUrl: String = MockConfig.DEFAULT_PHOTON_BASE_URL
    ): Result<GeocodingResult?> = withContext(Dispatchers.IO) {
        if (!point.isValid()) {
            return@withContext Result.success(null)
        }

        val normalizedBase = normalizeBaseUrl(baseUrl)
        val lang = supportedPhotonLanguage()
        // Round to 4 decimals (~11 m) to maximize cache hits during minor map adjustments.
        val latRounded = String.format(Locale.US, "%.4f", point.latitude)
        val lonRounded = String.format(Locale.US, "%.4f", point.longitude)
        val cacheKey = "$normalizedBase|$latRounded,$lonRounded|${lang.orEmpty()}"

        getCachedReverse(cacheKey)?.let { entry ->
            return@withContext Result.success(entry.value)
        }

        val urlBuilder = "$normalizedBase/reverse".toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid Photon URL"))

        urlBuilder.addQueryParameter("lat", String.format(Locale.US, "%.6f", point.latitude))
        urlBuilder.addQueryParameter("lon", String.format(Locale.US, "%.6f", point.longitude))
        urlBuilder.addQueryParameter("limit", "1")
        if (lang != null) {
            urlBuilder.addQueryParameter("lang", lang)
        }

        executeRequest(urlBuilder.build().toString()).map { body ->
            val result = PhotonParser.parseFeatureCollection(body).firstOrNull()
            putCachedReverse(cacheKey, result)
            result
        }
    }

    suspend fun testEndpoint(baseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        if (!MockConfig.isValidPhotonUrl(baseUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a valid https:// URL (or http://localhost for local testing).")
            )
        }
        val normalized = baseUrl.trim().trimEnd('/')
        val url = "$normalized/api".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("q", "London")
            ?.addQueryParameter("limit", "1")
            ?.build()
            ?.toString()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL format."))

        executeRequest(url).map { body ->
            val count = PhotonParser.parseFeatureCollection(body).size
            if (count > 0) "Connected successfully ($count test result returned)."
            else "Connected, but server returned no results."
        }
    }

    private fun executeRequest(url: String): Result<String> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(
                        IOException("Photon server returned HTTP ${response.code}")
                    )
                }
                val body = response.body.string()
                Result.success(body)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (MockConfig.isValidPhotonUrl(trimmed)) {
            trimmed
        } else {
            MockConfig.DEFAULT_PHOTON_BASE_URL
        }
    }

    /**
     * Public Photon returns HTTP 400 for unsupported lang codes; only pass supported
     * values and let Photon default to local names for all other device locales.
     */
    private fun supportedPhotonLanguage(): String? {
        val lang = Locale.getDefault().language.lowercase(Locale.US)
        return if (lang in SUPPORTED_PHOTON_LANGUAGES) lang else null
    }

    private fun getCachedSearch(key: String): List<GeocodingResult>? = synchronized(searchCache) {
        val entry = searchCache[key] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > CACHE_TTL_MS) {
            searchCache.remove(key)
            null
        } else {
            entry.value
        }
    }

    private fun putCachedSearch(key: String, results: List<GeocodingResult>) =
        synchronized(searchCache) {
            searchCache[key] = CacheEntry(results, System.currentTimeMillis())
        }

    private fun getCachedReverse(key: String): CacheEntry<GeocodingResult?>? =
        synchronized(reverseCache) {
            val entry = reverseCache[key] ?: return null
            if (System.currentTimeMillis() - entry.cachedAtMs > CACHE_TTL_MS) {
                reverseCache.remove(key)
                null
            } else {
                entry
            }
        }

    private fun putCachedReverse(key: String, result: GeocodingResult?) =
        synchronized(reverseCache) {
            reverseCache[key] = CacheEntry(result, System.currentTimeMillis())
        }

    companion object {
        private const val CACHE_MAX_SIZE = 80
        private const val CACHE_TTL_MS = 15 * 60 * 1000L
        private val SUPPORTED_PHOTON_LANGUAGES = setOf("en", "de", "fr")
    }
}
