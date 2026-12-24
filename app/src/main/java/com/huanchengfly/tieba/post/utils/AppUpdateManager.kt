package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.huanchengfly.tieba.post.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String?,
    val releaseUrl: String,
    val assetSize: Long,
)

sealed interface UpdateInstallResult {
    data object Started : UpdateInstallResult
    data object NeedInstallPermission : UpdateInstallResult
    data class Failed(val message: String) : UpdateInstallResult
}

/**
 * 应用在线更新：读取 GitHub Release 最新正式版本，比较版本号，
 * 下载 release-*.apk 并通过 FileProvider 交给系统安装。
 */
object AppUpdateManager {
    private const val REPO = "jin66god/LingTie"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val PREFS_NAME = "lingtie_update"
    private const val KEY_LAST_CHECK = "last_check_time"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        HttpClients.shared.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * 请求最新 Release；有新版本返回 [AppUpdateInfo]，已是最新返回 null。
     */
    suspend fun fetchLatestRelease(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "LingTie/${BuildConfig.VERSION_NAME}")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body?.string() ?: throw IOException("Empty response")
            val json = JSONObject(body)
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) {
                return@withContext null
            }
            val tag = json.optString("tag_name").trim()
            val title = json.optString("name").trim()
            val version = extractVersion(tag).ifEmpty { extractVersion(title) }
            if (version.isEmpty() || !isNewerVersion(version, BuildConfig.VERSION_NAME)) {
                return@withContext null
            }
            var downloadUrl: String? = null
            var assetSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                var preferred: JSONObject? = null
                var fallback: JSONObject? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    if (fallback == null) fallback = asset
                    if (name.startsWith("release-", ignoreCase = true)) {
                        preferred = asset
                        break
                    }
                }
                val chosen = preferred ?: fallback
                downloadUrl = chosen?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
                assetSize = chosen?.optLong("size", 0L) ?: 0L
            }
            AppUpdateInfo(
                versionName = version,
                releaseNotes = json.optString("body").trim(),
                downloadUrl = downloadUrl,
                releaseUrl = json.optString("html_url")
                    .ifBlank { "https://github.com/$REPO/releases/latest" },
                assetSize = assetSize,
            ).also { _availableUpdate.value = it }
        }
    }

    /**
     * 启动时静默检查：24 小时内最多查一次，失败静默忽略。
     */
    suspend fun checkForUpdateIfDue(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) return
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        runCatching { fetchLatestRelease() }
    }

    fun isReminderDismissed(context: Context, versionName: String): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DISMISSED_VERSION, null) == versionName

    fun dismissReminder(context: Context, versionName: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_VERSION, versionName)
            .apply()
    }

    fun downloadedApkFile(context: Context, versionName: String): File =
        File(
            File(context.applicationContext.cacheDir, UPDATE_DIR),
            "lingtie-$versionName.apk",
        )

    /**
     * 下载更新 APK 到应用缓存目录，支持断点复用（已下载完整则直接返回）。
     */
    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val url = info.downloadUrl ?: throw IOException("未找到可下载的安装包")
        val dir = File(context.applicationContext.cacheDir, UPDATE_DIR)
        if (!dir.exists()) dir.mkdirs()
        val target = downloadedApkFile(context, info.versionName)
        if (target.exists() && target.length() > 0L &&
            (info.assetSize <= 0L || target.length() == info.assetSize)
        ) {
            withContext(Dispatchers.Main) { onProgress(target.length(), target.length()) }
            return@withContext target
        }
        val part = File(dir, target.name + ".part")
        if (part.exists()) part.delete()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LingTie/${BuildConfig.VERSION_NAME}")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response")
            val total = body.contentLength().takeIf { it > 0L } ?: info.assetSize
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastNotifiedPercent = Int.MIN_VALUE
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val percent = if (total > 0L) (downloaded * 100 / total).toInt() else -1
                        if (percent != lastNotifiedPercent) {
                            lastNotifiedPercent = percent
                            withContext(Dispatchers.Main) { onProgress(downloaded, total) }
                        }
                    }
                    output.flush()
                    if (total > 0L && downloaded != total) {
                        throw IOException("下载不完整（$downloaded/$total）")
                    }
                }
            }
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
        withContext(Dispatchers.Main) { onProgress(target.length(), target.length()) }
        target
    }

    /**
     * 启动系统安装器；Android 8+ 未授予“安装未知应用”时先返回需要权限。
     */
    fun installApk(context: Context, apkFile: File): UpdateInstallResult {
        val appContext = context.applicationContext
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return UpdateInstallResult.Failed("安装包不存在")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            return UpdateInstallResult.NeedInstallPermission
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                appContext.packageName + ".share.FileProvider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            UpdateInstallResult.Started
        }.getOrElse {
            UpdateInstallResult.Failed(it.message ?: "无法启动安装程序")
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                appContext.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun openReleasePage(context: Context, url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun extractVersion(raw: String): String =
        Regex("""\d+(?:\.\d+)+""").find(raw)?.value ?: ""

    fun isNewerVersion(latest: String, current: String): Boolean =
        compareVersions(latest, current) > 0

    private fun compareVersions(a: String, b: String): Int {
        val aParts = versionParts(a)
        val bParts = versionParts(b)
        val size = maxOf(aParts.size, bParts.size)
        for (i in 0 until size) {
            val left = aParts.getOrElse(i) { 0L }
            val right = bParts.getOrElse(i) { 0L }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    private fun versionParts(version: String): List<Long> =
        Regex("""\d+""").findAll(version).map { it.value.toLongOrNull() ?: 0L }.toList()

    private const val UPDATE_DIR = "update_apk"
}
