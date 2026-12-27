package com.hellomusic.app.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.hellomusic.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data class UpToDate(val currentVersion: String) : UpdateState()
    data class Available(val release: ReleaseInfo, val currentVersion: String) : UpdateState()
    data class Downloading(
        val release: ReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState()
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

class AppUpdater(private val context: Context) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val currentVersionName: String = BuildConfig.VERSION_NAME

    private val updatesDir: File by lazy {
        File(context.cacheDir, "updates").apply { mkdirs() }
    }

    suspend fun checkForUpdate(silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (!silent) {
            _state.value = UpdateState.Checking
        }

        val endpoint =
            "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

        try {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "HelloMusic-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            if (code == 404) {
                if (!silent) {
                    _state.value = UpdateState.UpToDate(currentVersionName)
                }
                return@withContext
            }
            if (code !in 200..299) {
                if (!silent) {
                    _state.value = UpdateState.Error("ไม่สามารถตรวจสอบอัปเดตได้ (HTTP $code)")
                }
                return@withContext
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            val releaseNotes = json.optString("body", "").trim()
            val assets = json.optJSONArray("assets")

            var apkUrl = ""
            var apkName = "HelloMusic-$tagName.apk"
            var apkSize = 0L

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            if (remoteVersion.isBlank() || apkUrl.isBlank()) {
                if (!silent) {
                    _state.value = UpdateState.UpToDate(currentVersionName)
                }
                return@withContext
            }

            if (isNewerVersion(remoteVersion, currentVersionName)) {
                _state.value = UpdateState.Available(
                    release = ReleaseInfo(
                        versionName = remoteVersion,
                        tagName = tagName,
                        releaseNotes = releaseNotes.ifBlank { "เวอร์ชันใหม่พร้อมให้ติดตั้งแล้ว" },
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize
                    ),
                    currentVersion = currentVersionName
                )
            } else if (!silent) {
                _state.value = UpdateState.UpToDate(currentVersionName)
            }
        } catch (e: Exception) {
            if (!silent) {
                _state.value = UpdateState.Error(
                    "ตรวจสอบอัปเดตไม่สำเร็จ: ${e.localizedMessage ?: "ไม่มีการเชื่อมต่ออินเทอร์เน็ต"}"
                )
            }
        }
    }

    suspend fun downloadUpdate(release: ReleaseInfo) = withContext(Dispatchers.IO) {
        try {
            // Remove older cached APKs
            updatesDir.listFiles()?.forEach { it.delete() }
            val targetFile = File(updatesDir, release.apkFileName)

            _state.value = UpdateState.Downloading(
                release = release,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes
            )

            val connection = openFollowingRedirects(release.apkDownloadUrl)
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes

            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastEmit = 0L
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloaded += bytesRead
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L || downloaded == totalBytes) {
                            lastEmit = now
                            val progress = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            _state.value = UpdateState.Downloading(
                                release = release,
                                progress = progress,
                                downloadedBytes = downloaded,
                                totalBytes = totalBytes
                            )
                        }
                    }
                }
            }
            connection.disconnect()

            _state.value = UpdateState.ReadyToInstall(release = release, apkFile = targetFile)
        } catch (e: Exception) {
            _state.value = UpdateState.Error(
                "ดาวน์โหลดไฟล์อัปเดตไม่สำเร็จ: ${e.localizedMessage ?: "เกิดข้อผิดพลาด"}"
            )
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installApk(apkFile: File): Boolean {
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "HelloMusic-Android/${BuildConfig.VERSION_NAME}")
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return conn
                currentUrl = location
            } else {
                return conn
            }
        }
        return (URL(currentUrl).openConnection() as HttpURLConnection)
    }

    companion object {
        fun isNewerVersion(remote: String, current: String): Boolean {
            val remoteParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val currentParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }
    }
}
