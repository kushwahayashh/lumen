package com.lumen.tv.api

import android.util.Log
import androidx.compose.runtime.Immutable
import com.lumen.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.round

@Immutable
data class Media(
    val id: Int,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val overview: String,
    val rating: Double,
    val year: String,
    val mediaType: String, // "movie" | "tv"
)

@Immutable
data class RailData(
    val title: String,
    val items: List<Media>,
)

@Serializable
private data class TmdbListResponse(
    val results: List<TmdbItem> = emptyList(),
)

@Serializable
private data class TmdbItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String = "",
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
)

object TmdbApi {
    private val API_KEY = BuildConfig.TMDB_API_KEY
    private const val BASE = "https://api.themoviedb.org/3"
    private val PROXY = BuildConfig.TMDB_PROXY_URL

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun posterUrl(path: String?): String? =
        path?.let { "https://image.tmdb.org/t/p/w342$it" }

    fun backdropUrl(path: String?): String? =
        path?.let { "https://image.tmdb.org/t/p/w1280$it" }

    private fun normalize(item: TmdbItem, fallbackType: String): Media {
        val date = item.releaseDate ?: item.firstAirDate ?: ""
        val type = when (item.mediaType) {
            "tv", "movie" -> item.mediaType
            else -> fallbackType
        }
        return Media(
            id = item.id,
            title = item.title ?: item.name ?: "Untitled",
            posterPath = item.posterPath,
            backdropPath = item.backdropPath,
            overview = item.overview,
            rating = round(item.voteAverage * 10.0) / 10.0,
            year = if (date.length >= 4) date.substring(0, 4) else "",
            mediaType = type,
        )
    }

    private suspend fun get(path: String): List<TmdbItem> = withContext(Dispatchers.IO) {
        val sep = if (path.contains("?")) "&" else "?"
        val targetUrl = "$BASE$path${sep}api_key=$API_KEY"
        val requestUrl = if (PROXY.isNotBlank()) {
            "$PROXY${URLEncoder.encode(targetUrl, "UTF-8")}"
        } else {
            targetUrl
        }
        val req = Request.Builder().url(requestUrl).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("TMDB ${res.code} on $path")
            val body = res.body?.string() ?: "{}"
            json.decodeFromString<TmdbListResponse>(body).results
        }
    }

    suspend fun fetchHomeRails(): List<RailData> = coroutineScope {
        val specs = listOf(
            "Trending This Week" to "/trending/all/week",
            "Popular Movies" to "/movie/popular",
            "Top Rated" to "/movie/top_rated",
            "Coming Soon" to "/movie/upcoming",
        )

        val deferred = specs.map { (title, endpoint) ->
            title to async { runCatching { get(endpoint) } }
        }

        var firstError: Throwable? = null
        val rails = buildList {
            for ((title, job) in deferred) {
                val res = job.await()
                res.onSuccess { items ->
                    add(RailData(title, items.map { normalize(it, "movie") }))
                }.onFailure { err ->
                    Log.e("TmdbApi", "Failed to fetch rail '$title'", err)
                    if (firstError == null) firstError = err
                }
            }
        }

        if (rails.isEmpty()) {
            throw firstError ?: IllegalStateException("Failed to fetch TMDB rails")
        }
        rails
    }
}
