package com.lumen.tv.api

import androidx.compose.runtime.Immutable
import com.lumen.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
@Serializable
data class LibraryItem(
    val type: String, // "folder" | "file"
    val name: String,
    val path: String,
    val size: Long? = null,
    val sizeFormatted: String? = null,
    val duration: Int? = null,
    val durationFormatted: String? = null,
    val resolution: String? = null,
    val itemCount: Int? = null,
    val mtime: Double = 0.0,
) {
    val isFolder: Boolean get() = type == "folder"
}

@Immutable
@Serializable
data class LibraryListing(
    val path: String = "/",
    val parentPath: String? = null,
    val items: List<LibraryItem> = emptyList(),
)

@Serializable
private data class DiscoveryResponse(
    val url: String = "",
)

@Immutable
@Serializable
data class SidecarSubtitle(
    val name: String = "",
    val path: String = "",
    val label: String = "",
    val language: String? = null,
    val mimeType: String = "application/x-subrip",
)

@Serializable
private data class SubtitlesResponse(
    val subtitles: List<SidecarSubtitle> = emptyList(),
)

object LibraryApi {
    val DEFAULT_BASE: String = BuildConfig.LIBRARY_BASE_URL
    private val STREAM_PROXY: String = BuildConfig.STREAM_PROXY_URL

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private const val TUNNEL_TTL_MS = 5 * 60 * 1000L

    private val listingCache = ConcurrentHashMap<String, LibraryListing>()

    @Volatile
    private var cachedTunnelBase: String? = null

    @Volatile
    private var cachedTunnelAtMs: Long = 0L

    fun getCached(path: String): LibraryListing? = listingCache[path]

    fun invalidateTunnelCache() {
        cachedTunnelBase = null
        cachedTunnelAtMs = 0L
    }

    suspend fun fetchLibrary(
        path: String,
        baseUrl: String = DEFAULT_BASE,
    ): LibraryListing = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(path, "UTF-8")
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/list?path=$encoded")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Library ${res.code} on $path")
            val body = res.body?.string() ?: "{}"
            val parsed = json.decodeFromString<LibraryListing>(body)
            listingCache[path] = parsed
            parsed
        }
    }

    private fun wrapStreamProxy(directUrl: String): String {
        if (STREAM_PROXY.isBlank()) return directUrl
        val encoded = URLEncoder.encode(directUrl, "UTF-8").replace("+", "%20")
        return "$STREAM_PROXY$encoded"
    }

    /**
     * Resolve the Modal fast tunnel stream URL (refreshing automatically after
     * TTL or when `forceRefresh` is set) and wrap it through the Cloudflare
     * Worker stream proxy when configured.
     */
    suspend fun resolveStreamUrl(
        filePath: String,
        baseUrl: String = DEFAULT_BASE,
        forceRefresh: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val validCache = if (!forceRefresh && now - cachedTunnelAtMs < TUNNEL_TTL_MS) {
            cachedTunnelBase
        } else {
            null
        }

        val base = validCache ?: runCatching {
            val req = Request.Builder().url("${baseUrl.trimEnd('/')}/start").build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: "{}"
                    val url = json.decodeFromString<DiscoveryResponse>(body).url.trimEnd('/')
                    if (url.isNotEmpty()) {
                        cachedTunnelBase = url
                        cachedTunnelAtMs = System.currentTimeMillis()
                        url
                    } else null
                } else null
            }
        }.getOrNull() ?: baseUrl.trimEnd('/')

        val encoded = URLEncoder.encode(filePath, "UTF-8").replace("+", "%20")
        wrapStreamProxy("$base/stream?path=$encoded")
    }

    /**
     * Fetch matching sidecar subtitle files (.srt/.vtt/.ass/.ssa) sitting next
     * to [filePath] on the Modal backend. Returns an empty list on any error so
     * playback is never blocked.
     */
    suspend fun fetchSidecarSubtitles(
        filePath: String,
        baseUrl: String = DEFAULT_BASE,
    ): List<SidecarSubtitle> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(filePath, "UTF-8")
            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/subtitles?path=$encoded")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptyList()
                val body = res.body?.string() ?: "{}"
                json.decodeFromString<SubtitlesResponse>(body).subtitles
            }
        }.getOrDefault(emptyList())
    }

    fun parentOf(path: String): String {
        val trimmed = path.trimEnd('/')
        val idx = trimmed.lastIndexOf('/')
        return if (idx <= 0) "/" else trimmed.substring(0, idx)
    }

    fun formatDuration(sec: Int): String {
        val total = sec.coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        return if (h > 0) "${h}h ${m}m" else "${m.coerceAtLeast(1)}m"
    }
}
