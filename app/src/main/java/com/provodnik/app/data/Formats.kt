package com.provodnik.app.data

import android.webkit.MimeTypeMap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "svg", "ico", "dng", "raw")
private val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "3gp", "m4v", "flv", "ts")
private val AUDIO_EXT = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma", "amr")
private val DOCUMENT_EXT = setOf("doc", "docx", "odt", "rtf")
private val SPREADSHEET_EXT = setOf("xls", "xlsx", "ods", "csv")
private val PRESENTATION_EXT = setOf("ppt", "pptx", "odp")
private val TEXT_EXT = setOf("txt", "md", "log", "nfo", "ini", "cfg", "conf")
private val CODE_EXT = setOf(
    "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "html", "htm", "css", "xml",
    "json", "yaml", "yml", "sh", "bat", "cmd", "c", "cpp", "h", "hpp", "cs", "php",
    "sql", "gradle", "toml", "properties",
)
private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso")
private val APK_EXT = setOf("apk", "apks", "xapk", "aab")

fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun fileKind(name: String, isDir: Boolean, mime: String? = null): FileKind {
    if (isDir) return FileKind.FOLDER
    val ext = extensionOf(name)
    val m = mime?.lowercase(Locale.ROOT).orEmpty()
    return when {
        ext in IMAGE_EXT -> FileKind.IMAGE
        ext in VIDEO_EXT -> FileKind.VIDEO
        ext in AUDIO_EXT -> FileKind.AUDIO
        ext == "pdf" -> FileKind.PDF
        ext in DOCUMENT_EXT -> FileKind.DOCUMENT
        ext in SPREADSHEET_EXT -> FileKind.SPREADSHEET
        ext in PRESENTATION_EXT -> FileKind.PRESENTATION
        ext in TEXT_EXT -> FileKind.TEXT
        ext in CODE_EXT -> FileKind.CODE
        ext in ARCHIVE_EXT -> FileKind.ARCHIVE
        ext in APK_EXT -> FileKind.APK
        m.startsWith("image/") -> FileKind.IMAGE
        m.startsWith("video/") -> FileKind.VIDEO
        m.startsWith("audio/") -> FileKind.AUDIO
        m == "application/pdf" -> FileKind.PDF
        m.startsWith("text/") -> FileKind.TEXT
        m == "application/vnd.android.package-archive" -> FileKind.APK
        m.contains("zip") || m.contains("rar") || m.contains("compressed") || m.contains("tar") -> FileKind.ARCHIVE
        else -> FileKind.OTHER
    }
}

fun mimeTypeFor(name: String): String {
    val ext = extensionOf(name)
    val fallback = mapOf(
        "apk" to "application/vnd.android.package-archive",
        "apks" to "application/vnd.android.package-archive",
        "xapk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "log" to "text/plain",
        "pdf" to "application/pdf",
        "json" to "application/json",
        "csv" to "text/csv",
        "mp4" to "video/mp4",
        "mkv" to "video/x-matroska",
        "mp3" to "audio/mpeg",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "fb2" to "application/x-fictionbook+xml",
        "epub" to "application/epub+zip",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    )
    val known = runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }.getOrNull()
    return known ?: fallback[ext] ?: "application/octet-stream"
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "—"
    if (bytes < 1024) return "$bytes Б"
    val units = arrayOf("КБ", "МБ", "ГБ", "ТБ")
    var value = bytes / 1024.0
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    val pattern = when {
        value >= 100 -> "%.0f"
        value >= 10 -> "%.1f"
        else -> "%.2f"
    }
    var text = String.format(Locale.US, pattern, value)
    if (text.contains('.')) text = text.trimEnd('0').trimEnd('.')
    return text.replace('.', ',') + " " + units[index]
}

private val dateTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
}

private val shortDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
}

fun formatDate(millis: Long): String {
    if (millis <= 0L) return "—"
    return dateTimeFormatter.get()!!.format(Date(millis))
}

fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return "—"
    return shortDateFormatter.get()!!.format(Date(millis))
}

fun validateFileName(name: String): String? {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "Введите имя"
    if (trimmed == "." || trimmed == "..") return "Недопустимое имя"
    if (trimmed.any { it == '/' || it == '\\' || it == '\u0000' }) return "Имя не может содержать / или \\"
    if (trimmed.any { it.code < 32 }) return "Имя содержит недопустимые символы"
    if (trimmed.length > 255) return "Слишком длинное имя"
    return null
}

fun uniqueNameIn(dir: File, desired: String): String {
    if (!File(dir, desired).exists()) return desired
    val dot = desired.lastIndexOf('.')
    val base: String
    val ext: String
    if (dot > 0) {
        base = desired.substring(0, dot)
        ext = desired.substring(dot)
    } else {
        base = desired
        ext = ""
    }
    var n = 1
    while (true) {
        val candidate = "$base ($n)$ext"
        if (!File(dir, candidate).exists()) return candidate
        n++
    }
}

fun uniqueFileIn(dir: File, desired: String): File = File(dir, uniqueNameIn(dir, desired))

fun sanitizeDownloadName(name: String): String {
    val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
    val cleaned = buildString {
        for (ch in base) {
            append(if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"' || ch == '<' || ch == '>' || ch == '|' || ch.code < 32) '_' else ch)
        }
    }.trim().trimEnd('.').ifEmpty { "file.bin" }
    return if (cleaned == "." || cleaned == "..") "file.bin" else cleaned
}

fun joinLocalPath(dir: String, name: String): String = when {
    dir == "/" -> "/$name"
    dir.endsWith("/") -> "$dir$name"
    else -> "$dir/$name"
}

fun joinRemotePath(dir: String, name: String): String {
    if (dir.isEmpty()) return name
    val windows = dir.contains('\\') || (dir.length >= 2 && dir[1] == ':')
    val sep = if (windows) "\\" else "/"
    return if (dir.endsWith("\\") || dir.endsWith("/")) "$dir$name" else "$dir$sep$name"
}

fun normalizeBasePath(raw: String): String = raw.trim().replace('\\', '/').trim('/')

fun <T : FileItem> sortFileItems(
    items: List<T>,
    key: SortKey,
    ascending: Boolean,
    foldersFirst: Boolean = true,
): List<T> {
    val nameCmp: Comparator<T> = compareBy { it.name.lowercase(Locale.ROOT) }
    val valueCmp: Comparator<T> = when (key) {
        SortKey.NAME -> nameCmp
        SortKey.SIZE -> compareBy<T> { it.size }.thenBy { it.name.lowercase(Locale.ROOT) }
        SortKey.DATE -> compareBy<T> { it.lastModified }.thenBy { it.name.lowercase(Locale.ROOT) }
        SortKey.TYPE -> compareBy<T> { it.kind.ordinal }.thenBy { it.name.lowercase(Locale.ROOT) }
    }
    val dirs = items.filter { it.isDir }.sortedWith(if (ascending) nameCmp else nameCmp.reversed())
    val files = items.filter { !it.isDir }.sortedWith(if (ascending) valueCmp else valueCmp.reversed())
    return if (foldersFirst) dirs + files else (dirs + files).sortedWith(if (ascending) valueCmp else valueCmp.reversed())
}
