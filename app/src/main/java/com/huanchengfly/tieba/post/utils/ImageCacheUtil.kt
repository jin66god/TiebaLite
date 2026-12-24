package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.webkit.WebView
import com.github.panpf.sketch.sketch
import java.io.File
import java.math.BigDecimal
import kotlin.concurrent.thread

/**
 * 图片缓存工具类
 * Created by Trojx on 2016/10/10 0010.
 */
object ImageCacheUtil {
    const val DEFAULT_DISK_CACHE_DIR = "image_manager_disk_cache"
    private const val TEMP_CACHE_MAX_AGE_MILLIS = 3L * 24 * 60 * 60 * 1000
    private val TEMP_CACHE_ROOT_FILES = setOf(
        "cropped_portrait",
        "origin_background.jpg",
    )

    data class CacheUsage(
        val imageBytes: Long = 0L,
        val temporaryBytes: Long = 0L,
        val emoticonBytes: Long = 0L,
        val otherBytes: Long = 0L,
    ) {
        val totalBytes: Long
            get() = imageBytes + temporaryBytes + emoticonBytes + otherBytes
    }

    /**
     * 清除图片磁盘缓存
     */
    fun clearImageDiskCache(context: Context) {
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                thread {
                    context.sketch
                        .downloadCache
                        .clear()
                    context.sketch
                        .resultCache
                        .clear()
                }
            } else {
                context.sketch
                    .downloadCache
                    .clear()
                context.sketch
                    .resultCache
                    .clear()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 清除图片内存缓存
     */
    fun clearImageMemoryCache(context: Context) {
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) { //只能在主线程执行
                context.sketch
                    .memoryCache
                    .clear()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 清除图片所有缓存
     */
    fun clearImageAllCache(context: Context) {
        clearImageDiskCache(context)
        clearImageMemoryCache(context)
        deleteFolderFile(
            File(context.cacheDir, DEFAULT_DISK_CACHE_DIR).path,
            false,
        )
        context.externalCacheDir?.let {
            deleteFolderFile(
                File(it, DEFAULT_DISK_CACHE_DIR).path,
                false,
            )
        }
        clearTemporaryCache(context)
    }

    fun clearAppCache(context: Context) {
        clearImageAllCache(context)
        deleteFolderFile(getEmoticonCacheDir(context).path, true)
        clearWebViewCache(context)
    }

    fun trimExpiredTemporaryFiles(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ) {
        val cutoff = now - TEMP_CACHE_MAX_AGE_MILLIS
        deleteFilesOlderThan(File(context.cacheDir, ".shareTemp"), cutoff)
        getTemporaryRootFiles(context)
            .filter { it.lastModified() < cutoff }
            .forEach { it.delete() }
    }

    fun getCacheUsage(context: Context): CacheUsage {
        val imageBytes = runCatching {
            context.sketch.run {
                downloadCache.size + resultCache.size
            }
        }.getOrDefault(0L) + getLegacyImageCacheSize(context)
        val temporaryBytes = getTemporaryCacheSize(context)
        val emoticonBytes = getFolderSize(getEmoticonCacheDir(context))
        val allCacheBytes =
            getFolderSize(context.cacheDir) +
                (context.externalCacheDir?.let(::getFolderSize) ?: 0L)
        val knownBytes = imageBytes + temporaryBytes + emoticonBytes
        return CacheUsage(
            imageBytes = imageBytes,
            temporaryBytes = temporaryBytes,
            emoticonBytes = emoticonBytes,
            otherBytes = (allCacheBytes - knownBytes).coerceAtLeast(0L),
        )
    }

    /**
     * 获取缓存大小
     *
     * @return CacheSize
     */
    fun getCacheSize(context: Context): String {
        try {
            return getFormatSize(getCacheUsage(context).totalBytes.toDouble())
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return ""
    }

    private fun getLegacyImageCacheSize(context: Context): Long =
        getFolderSize(File(context.cacheDir, DEFAULT_DISK_CACHE_DIR)) +
            (context.externalCacheDir?.let {
                getFolderSize(File(it, DEFAULT_DISK_CACHE_DIR))
            } ?: 0L)

    private fun getEmoticonCacheDir(context: Context): File =
        File(context.externalCacheDir ?: context.cacheDir, "emoticon")

    private fun getTemporaryCacheSize(context: Context): Long =
        getFolderSize(File(context.cacheDir, ".shareTemp")) +
            getTemporaryRootFiles(context).sumOf { it.length() }

    private fun getTemporaryRootFiles(context: Context): List<File> =
        context.cacheDir.listFiles().orEmpty().filter { file ->
            file.isFile && (
                file.name.startsWith("im_img_") ||
                    file.name in TEMP_CACHE_ROOT_FILES
                )
        }

    private fun clearTemporaryCache(context: Context) {
        deleteFolderFile(File(context.cacheDir, ".shareTemp").path, true)
        getTemporaryRootFiles(context).forEach { it.delete() }
    }

    private fun clearWebViewCache(context: Context) {
        val clear: () -> Unit = {
            runCatching {
                val webView = WebView(context.applicationContext)
                try {
                    webView.clearCache(true)
                } finally {
                    webView.destroy()
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            clear()
        } else {
            Handler(Looper.getMainLooper()).post(clear)
        }
    }

    private fun deleteFilesOlderThan(directory: File, cutoff: Long) {
        if (!directory.isDirectory) return
        directory.walkTopDown()
            .filter { it.isFile && it.lastModified() < cutoff }
            .forEach { it.delete() }
        directory.walkBottomUp()
            .filter { it != directory && it.isDirectory && it.list()?.isEmpty() == true }
            .forEach { it.delete() }
    }

    /**
     * 获取指定文件夹内所有文件大小的和
     *
     * @param file file
     * @return size
     */
    private fun getFolderSize(file: File): Long {
        var size: Long = 0
        try {
            val fileList = file.listFiles() ?: return 0
            for (aFileList in fileList) {
                size = if (aFileList.isDirectory) {
                    size + getFolderSize(aFileList)
                } else {
                    size + aFileList.length()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return size
    }

    /**
     * 删除指定目录下的文件，这里用于缓存的删除
     *
     * @param filePath       filePath
     * @param deleteThisPath deleteThisPath
     */
    private fun deleteFolderFile(filePath: String, deleteThisPath: Boolean) {
        if (!TextUtils.isEmpty(filePath)) {
            try {
                val file = File(filePath)
                if (file.isDirectory) {
                    file.listFiles()?.forEach {
                        deleteFolderFile(it.absolutePath, true)
                    }
                }
                if (deleteThisPath) {
                    if (!file.isDirectory) {
                        file.delete()
                    } else {
                        if (file.listFiles().isNullOrEmpty()) {
                            file.delete()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 格式化单位
     *
     * @param size size
     * @return size
     */
    fun getFormatSize(size: Double): String {
        val kiloByte = size / 1024
        if (kiloByte < 1) {
            return size.toString() + "B"
        }
        val megaByte = kiloByte / 1024
        if (megaByte < 1) {
            val result1 = BigDecimal(java.lang.Double.toString(kiloByte))
            return result1.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString() + "KB"
        }
        val gigaByte = megaByte / 1024
        if (gigaByte < 1) {
            val result2 = BigDecimal(java.lang.Double.toString(megaByte))
            return result2.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString() + "MB"
        }
        val teraBytes = gigaByte / 1024
        if (teraBytes < 1) {
            val result3 = BigDecimal(java.lang.Double.toString(gigaByte))
            return result3.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString() + "GB"
        }
        val result4 = BigDecimal(teraBytes)
        return result4.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString() + "TB"
    }
}
