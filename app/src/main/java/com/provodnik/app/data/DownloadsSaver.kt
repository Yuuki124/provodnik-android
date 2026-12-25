package com.provodnik.app.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

data class SavedFile(val uri: Uri?, val displayPath: String, val fileName: String)

/**
 * Сохранение скачанных файлов в общую папку «Загрузки/Provodnik».
 * На Android 10+ используется MediaStore (не требует разрешения на запись),
 * на более старых версиях — прямая запись в Download.
 */
object DownloadsSaver {
    fun save(context: Context, name: String, mime: String, write: (OutputStream) -> Unit): SavedFile {
        val safeName = sanitizeDownloadName(name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Provodnik")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: throw IOException("Не удалось создать файл в «Загрузки»")
            try {
                resolver.openOutputStream(uri)?.use { out -> write(out) }
                    ?: throw IOException("Не удалось открыть файл для записи")
                val finish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, finish, null, null)
                return SavedFile(uri, "${Environment.DIRECTORY_DOWNLOADS}/Provodnik/$safeName", safeName)
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dir = File(downloads, "Provodnik")
            if (!dir.exists() && !dir.mkdirs()) throw IOException("Не удалось создать папку «Загрузки/Provodnik»")
            val file = uniqueFileIn(dir, safeName)
            FileOutputStream(file).use { out -> write(out) }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mime), null)
            return SavedFile(null, file.absolutePath, file.name)
        }
    }
}
