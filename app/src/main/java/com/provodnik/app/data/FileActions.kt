package com.provodnik.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object FileActions {
    fun authority(context: Context): String = "${context.packageName}.files"

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, authority(context), file)

    fun openFile(context: Context, file: File, mime: String = mimeTypeFor(file.name)): Boolean {
        return try {
            openUri(context, uriFor(context, file), mime)
        } catch (_: Throwable) {
            false
        }
    }

    fun openUri(context: Context, uri: Uri, mime: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun shareFiles(context: Context, files: List<File>): Boolean {
        val real = files.filter { it.isFile && it.exists() }
        if (real.isEmpty()) return false
        return try {
            val uris = ArrayList(real.map { uriFor(context, it) })
            val mime = if (real.size == 1) mimeTypeFor(real.first().name) else "*/*"
            val intent = if (real.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            false
        }
    }
}
