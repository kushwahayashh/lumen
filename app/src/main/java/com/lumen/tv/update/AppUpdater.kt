package com.lumen.tv.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.lumen.tv.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateState(
    val updating: Boolean = false,
    val progress: Int = 0,
    val status: String = "Update",
)

/**
 * Self-updater via GitHub Releases. Downloads the rolling `latest` Lumen.apk
 * in an application-scoped coroutine so leaving Settings does not abort the
 * download, writes atomically via a `.tmp` file, checks Android 8+ install
 * permission, and hands the completed APK to Android's package installer.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private val APK_URL = BuildConfig.UPDATE_APK_URL
    private const val FILE_NAME = "lumen-update.apk"
    private const val TMP_FILE_NAME = "lumen-update.apk.tmp"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun cleanupStaleApk(context: Context) {
        if (_state.value.updating) return
        val appContext = context.applicationContext
        scope.launch {
            runCatching { File(appContext.filesDir, FILE_NAME).delete() }
            runCatching { File(appContext.filesDir, TMP_FILE_NAME).delete() }
        }
    }

    fun startUpdate(context: Context) {
        if (_state.value.updating) return
        val appContext = context.applicationContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            scope.launch {
                _state.value = UpdateState(updating = false, progress = 0, status = "Allow installs")
                withContext(Dispatchers.Main) {
                    runCatching {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${appContext.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        appContext.startActivity(settingsIntent)
                    }.onFailure { err ->
                        Log.e(TAG, "Failed to open unknown app sources settings", err)
                    }
                }
                delay(2500)
                if (!_state.value.updating) {
                    _state.value = UpdateState()
                }
            }
            return
        }

        if (APK_URL.isBlank()) {
            scope.launch {
                _state.value = UpdateState(updating = false, progress = 0, status = "No URL")
                delay(2000)
                _state.value = UpdateState()
            }
            return
        }

        _state.value = UpdateState(updating = true, progress = 0, status = "Updating…")
        scope.launch {
            val tmpFile = File(appContext.filesDir, TMP_FILE_NAME)
            val outFile = File(appContext.filesDir, FILE_NAME)
            try {
                if (tmpFile.exists()) tmpFile.delete()
                val req = Request.Builder().url(APK_URL).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    val body = res.body ?: error("Empty response")
                    val total = body.contentLength()
                    var downloaded = 0L
                    var lastPct = -1

                    body.byteStream().use { input ->
                        tmpFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0L) {
                                    val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        _state.value = UpdateState(
                                            updating = true,
                                            progress = pct,
                                            status = "$pct%",
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (total > 0L && downloaded != total) {
                        error("Incomplete download ($downloaded/$total bytes)")
                    }
                }

                if (outFile.exists() && !outFile.delete()) {
                    Log.w(TAG, "Could not delete previous APK before rename")
                }
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }

                withContext(Dispatchers.Main) {
                    val uri = FileProvider.getUriForFile(
                        appContext,
                        "${appContext.packageName}.fileprovider",
                        outFile,
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    appContext.startActivity(intent)
                }
                _state.value = UpdateState()
            } catch (e: Exception) {
                Log.e(TAG, "App update failed", e)
                runCatching { tmpFile.delete() }
                _state.value = UpdateState(updating = false, progress = 0, status = "Failed")
                delay(2000)
                if (!_state.value.updating) {
                    _state.value = UpdateState()
                }
            }
        }
    }
}
