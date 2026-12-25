package com.provodnik.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ThumbnailLoader {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun load(
        context: Context,
        path: String,
        kind: FileKind,
        version: Long = 0L,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        if (kind != FileKind.IMAGE && kind != FileKind.VIDEO && kind != FileKind.APK) return@withContext null
        val key = "$path@$version"
        cache.get(key)?.let { return@withContext it.asImageBitmap() }
        val bitmap = runCatching { decode(context.applicationContext, path, kind) }.getOrNull()
            ?: return@withContext null
        cache.put(key, bitmap)
        bitmap.asImageBitmap()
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
        while ((bounds.outWidth / sample) > 360 || (bounds.outHeight / sample) > 360) sample *= 2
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
            retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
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
