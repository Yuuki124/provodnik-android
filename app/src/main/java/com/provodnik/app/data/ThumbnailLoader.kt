package com.provodnik.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Кэшируемая загрузка миниатюр для списков и сеток.
 *
 * Оптимизации для плавной прокрутки:
 * - не больше 3 параллельных декодирований (Semaphore);
 * - двухуровневый кэш: память (LruCache) + диск (cacheDir/thumbnails);
 * - неудачные попытки запоминаются, чтобы не декодировать файл повторно;
 * - видео декодируется сразу в уменьшенном размере (API 27+).
 */
object ThumbnailLoader {
    private const val TARGET_IMAGE_SIZE = 256
    private const val VIDEO_TIME_US = 500_000L
    private const val DISK_CACHE_LIMIT = 1200
    private const val MAX_FAILED_KEYS = 800

    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt().coerceIn(8 * 1024 * 1024, 32 * 1024 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val semaphore = Semaphore(3)
    private val diskWrites = AtomicInteger(0)

    private fun keyFor(path: String, kind: FileKind, version: Long): String =
        "$path@$version@${kind.name}"

    fun peekMemory(path: String, kind: FileKind, version: Long = 0L): ImageBitmap? {
        cache.get(keyFor(path, kind, version))?.let { return it.asImageBitmap() }
        return null
    }

    suspend fun load(
        context: Context,
        path: String,
        kind: FileKind,
        version: Long = 0L,
    ): ImageBitmap? {
        if (kind != FileKind.IMAGE && kind != FileKind.VIDEO && kind != FileKind.APK) return null
        val key = keyFor(path, kind, version)
        cache.get(key)?.let { return it.asImageBitmap() }
        if (key in failed) return null
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it.asImageBitmap() }
            if (key in failed) return@withContext null
            semaphore.withPermit {
                currentCoroutineContext().ensureActive()
                cache.get(key)?.let { return@withPermit it.asImageBitmap() }
                if (key in failed) return@withPermit null

                var bitmap = readFromDisk(appContext, key)
                if (bitmap == null) {
                    currentCoroutineContext().ensureActive()
                    bitmap = runCatching { decode(appContext, path, kind) }.getOrNull()
                    if (bitmap != null) writeToDisk(appContext, key, bitmap, kind)
                }
                if (bitmap == null) {
                    if (failed.size > MAX_FAILED_KEYS) failed.clear()
                    failed.add(key)
                    return@withPermit null
                }
                cache.put(key, bitmap)
                bitmap.asImageBitmap()
            }
        }
    }

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, "thumbnails").apply { if (!exists()) mkdirs() }

    private fun diskFile(context: Context, key: String, extension: String): File {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))
        val hash = buildString(digest.size * 2) {
            for (byte in digest) {
                val value = byte.toInt() and 0xFF
                append(value.toString(16).padStart(2, '0'))
            }
        }
        return File(cacheDir(context), hash + extension)
    }

    private fun readFromDisk(context: Context, key: String): Bitmap? {
        for (extension in arrayOf(".jpg", ".png")) {
            val file = diskFile(context, key, extension)
            if (!file.exists()) continue
            val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            if (bitmap != null) return bitmap
            runCatching { file.delete() }
        }
        return null
    }

    private fun writeToDisk(context: Context, key: String, bitmap: Bitmap, kind: FileKind) {
        runCatching {
            val png = kind == FileKind.APK
            val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val extension = if (png) ".png" else ".jpg"
            val target = diskFile(context, key, extension)
            val temp = File(target.parentFile, target.name + ".tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(format, if (png) 100 else 82, out)
            }
            if (temp.renameTo(target)) {
                if (diskWrites.incrementAndGet() % 64 == 0) trimDiskCache(context)
            } else {
                temp.delete()
            }
        }
    }

    private fun trimDiskCache(context: Context) {
        runCatching {
            val files = cacheDir(context).listFiles()?.filter { it.isFile } ?: return
            if (files.size <= DISK_CACHE_LIMIT) return
            files.sortedBy { it.lastModified() }
                .take(files.size - DISK_CACHE_LIMIT + 200)
                .forEach { it.delete() }
        }
    }

    private fun decode(context: Context, path: String, kind: FileKind): Bitmap? = when (kind) {
        FileKind.IMAGE -> decodeImage(path)
        FileKind.VIDEO -> decodeVideo(path)
        FileKind.APK -> decodeApk(context, path)
        else -> null
    }

    private fun decodeImage(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth / sample) > TARGET_IMAGE_SIZE || (bounds.outHeight / sample) > TARGET_IMAGE_SIZE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(path, options)
    }

    private fun decodeVideo(path: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    VIDEO_TIME_US,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    TARGET_IMAGE_SIZE,
                    TARGET_IMAGE_SIZE,
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    TARGET_IMAGE_SIZE,
                    TARGET_IMAGE_SIZE,
                )
            } else {
                retriever.getFrameAtTime(VIDEO_TIME_US, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeApk(context: Context, path: String): Bitmap? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(path, 0) ?: return null
        val appInfo = info.applicationInfo ?: return null
        appInfo.sourceDir = path
        appInfo.publicSourceDir = path
        val drawable = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull() ?: return null
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, 96, 96)
        drawable.draw(canvas)
        return bitmap
    }
}
