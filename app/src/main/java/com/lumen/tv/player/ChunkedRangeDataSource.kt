package com.lumen.tv.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import kotlin.math.min

/**
 * Wraps an HTTP [DataSource] so unbounded (open-ended) reads are fetched in
 * fixed-size HTTP Range chunks (default 8 MiB).
 *
 * Cloudflare Workers and edge proxies can reset or drop long-lived / paused
 * single HTTP streams during a 2-hour movie. Fetching finite chunks keeps every
 * HTTP request short (~1–2s) while still reporting the full file length from
 * `Content-Range` so ExoPlayer seeking and Matroska Cues work identically.
 */
@UnstableApi
class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedRangeDataSource(upstreamFactory.createDataSource(), chunkSizeBytes)
    }

    private var baseSpec: DataSpec? = null
    private var upstreamOpen = false
    private var chunkingActive = false
    private var currentPos = 0L
    private var requestedRemaining = C.LENGTH_UNSET.toLong()
    private var totalFileLength = C.LENGTH_UNSET.toLong()
    private var currentChunkRemaining = C.LENGTH_UNSET.toLong()
    private var advancedInChunk = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        closeQuietly()
        baseSpec = dataSpec
        currentPos = dataSpec.position
        requestedRemaining = dataSpec.length
        totalFileLength = C.LENGTH_UNSET.toLong()
        currentChunkRemaining = C.LENGTH_UNSET.toLong()
        chunkingActive = false
        advancedInChunk = false

        if (requestedRemaining == 0L) {
            return 0L
        }

        val chunkLen = nextChunkLength()
        val chunkSpec = dataSpec.buildUpon()
            .setPosition(currentPos)
            .setLength(chunkLen)
            .build()

        val upstreamLen = upstream.open(chunkSpec)
        upstreamOpen = true

        val parsed = parseContentRange(upstream.responseHeaders)
        if (parsed != null) {
            if (parsed.start != currentPos) {
                closeQuietly()
                throw IOException(
                    "Unexpected Content-Range start ${parsed.start} for requested offset $currentPos",
                )
            }
            chunkingActive = true
            totalFileLength = parsed.totalSize
            currentChunkRemaining = (parsed.end - parsed.start + 1L).coerceAtLeast(0L)
            val fileRemaining = (totalFileLength - dataSpec.position).coerceAtLeast(0L)
            return if (requestedRemaining != C.LENGTH_UNSET.toLong()) {
                min(requestedRemaining, fileRemaining)
            } else {
                fileRemaining
            }
        }

        // Upstream did not return 206 Content-Range (e.g. 200 OK full stream).
        // Pass through directly without further chunking.
        currentChunkRemaining = upstreamLen
        return upstreamLen
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        while (true) {
            if (isAtEnd()) return C.RESULT_END_OF_INPUT

            if (!upstreamOpen || (chunkingActive && currentChunkRemaining == 0L)) {
                openNextChunk()
                if (isAtEnd()) return C.RESULT_END_OF_INPUT
            }

            val bytesRead = upstream.read(buffer, offset, length)
            if (bytesRead == C.RESULT_END_OF_INPUT) {
                if (chunkingActive && !isAtEnd()) {
                    closeQuietly()
                    if (!advancedInChunk) {
                        throw IOException(
                            "Upstream closed without progress at byte $currentPos of $totalFileLength",
                        )
                    }
                    continue
                }
                return C.RESULT_END_OF_INPUT
            }

            if (bytesRead > 0) {
                advancedInChunk = true
                currentPos += bytesRead
                if (requestedRemaining != C.LENGTH_UNSET.toLong()) {
                    requestedRemaining = (requestedRemaining - bytesRead).coerceAtLeast(0L)
                }
                if (currentChunkRemaining != C.LENGTH_UNSET.toLong()) {
                    currentChunkRemaining = (currentChunkRemaining - bytesRead).coerceAtLeast(0L)
                }
            }
            return bytesRead
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    @Throws(IOException::class)
    override fun close() {
        baseSpec = null
        chunkingActive = false
        advancedInChunk = false
        requestedRemaining = C.LENGTH_UNSET.toLong()
        totalFileLength = C.LENGTH_UNSET.toLong()
        currentChunkRemaining = C.LENGTH_UNSET.toLong()
        if (upstreamOpen) {
            upstreamOpen = false
            upstream.close()
        }
    }

    private fun isAtEnd(): Boolean {
        if (requestedRemaining == 0L) return true
        if (totalFileLength != C.LENGTH_UNSET.toLong() && currentPos >= totalFileLength) return true
        return false
    }

    private fun nextChunkLength(): Long {
        var len = chunkSizeBytes
        if (requestedRemaining != C.LENGTH_UNSET.toLong()) {
            len = min(len, requestedRemaining)
        }
        if (totalFileLength != C.LENGTH_UNSET.toLong()) {
            val fileRem = (totalFileLength - currentPos).coerceAtLeast(0L)
            len = min(len, fileRem)
        }
        return len.coerceAtLeast(1L)
    }

    @Throws(IOException::class)
    private fun openNextChunk() {
        closeQuietly()
        advancedInChunk = false
        val spec = baseSpec ?: throw IOException("DataSource not opened")
        if (isAtEnd()) return

        val chunkLen = nextChunkLength()
        val chunkSpec = spec.buildUpon()
            .setPosition(currentPos)
            .setLength(chunkLen)
            .build()

        upstream.open(chunkSpec)
        upstreamOpen = true

        val parsed = parseContentRange(upstream.responseHeaders)
        if (parsed == null) {
            closeQuietly()
            throw IOException("Expected 206 Content-Range response for chunk at byte $currentPos")
        }
        if (parsed.start != currentPos) {
            closeQuietly()
            throw IOException(
                "Unexpected Content-Range start ${parsed.start} for requested offset $currentPos",
            )
        }
        totalFileLength = parsed.totalSize
        currentChunkRemaining = (parsed.end - parsed.start + 1L).coerceAtLeast(0L)
    }

    private fun closeQuietly() {
        if (upstreamOpen) {
            upstreamOpen = false
            runCatching { upstream.close() }
        }
    }

    private data class ContentRange(val start: Long, val end: Long, val totalSize: Long)

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES: Long = 8L * 1024L * 1024L // 8 MiB
        private val CONTENT_RANGE_REGEX = Regex("bytes\\s+(\\d+)-(\\d+)/(\\d+)", RegexOption.IGNORE_CASE)

        private fun parseContentRange(headers: Map<String, List<String>>): ContentRange? {
            val raw = headers.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
                ?: return null
            val m = CONTENT_RANGE_REGEX.find(raw) ?: return null
            val start = m.groupValues[1].toLongOrNull() ?: return null
            val end = m.groupValues[2].toLongOrNull() ?: return null
            val total = m.groupValues[3].toLongOrNull() ?: return null
            if (end < start || total <= 0L) return null
            return ContentRange(start, end, total)
        }
    }
}
