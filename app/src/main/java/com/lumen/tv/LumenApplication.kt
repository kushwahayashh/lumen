package com.lumen.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.lumen.tv.update.AppUpdater
import java.io.File

class LumenApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        AppUpdater.cleanupStaleApk(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(cacheDir, "image_cache"))
                .maxSizeBytes(120L * 1024 * 1024)
                .build()
        }
        .respectCacheHeaders(false)
        .crossfade(200)
        .build()
}
