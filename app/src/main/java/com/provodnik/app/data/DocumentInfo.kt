package com.provodnik.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

fun documentName(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    val name = queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "file"
    return name.substringAfterLast('/').ifBlank { "file" }
}

fun documentSize(context: Context, uri: Uri): Long {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    }.getOrNull()
    if (queried != null && queried >= 0L) return queried
    return runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it >= 0L } ?: -1L
}
