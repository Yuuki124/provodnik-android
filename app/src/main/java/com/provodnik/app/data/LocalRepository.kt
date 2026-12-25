package com.provodnik.app.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LocalRepository(private val context: Context) {

    private data class RawRow(
        val path: String,
        val name: String,
        val size: Long,
        val modified: Long,
        val mime: String?,
    )

    private data class CachedInfo(val at: Long, val info: StorageInfo)

    private val infoCache = HashMap<String, CachedInfo>()

    private val filesUri: Uri
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

    // ---------- Хранилища ----------

    fun storageRoots(): List<StorageRoot> {
        val result = mutableListOf<StorageRoot>()
        val primary = Environment.getExternalStorageDirectory()
        val seen = mutableSetOf(primary.absolutePath)
        result += StorageRoot("Внутреннее хранилище", primary.absolutePath, removable = false)

        val externalDirs = runCatching { context.getExternalFilesDirs(null) }.getOrNull().orEmpty()
        for (dir in externalDirs) {
            if (dir == null) continue
            val path = dir.absolutePath
            val marker = path.indexOf("/Android/data/")
            if (marker <= 0) continue
            val rootPath = path.substring(0, marker)
            if (rootPath.isNotBlank() && seen.add(rootPath)) {
                result += StorageRoot("SD-карта", rootPath, removable = true)
            }
        }
        return result
    }

    // ---------- Локальные папки ----------

    fun listDirectory(dir: File, showHidden: Boolean = false): List<LocalEntry> {
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return emptyList()
        return files.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { f ->
                val isDir = f.isDirectory
                LocalEntry(
                    name = f.name,
                    path = f.absolutePath,
                    isDir = isDir,
                    size = if (isDir) 0L else runCatching { f.length() }.getOrDefault(0L),
                    lastModified = runCatching { f.lastModified() }.getOrDefault(0L),
                    kind = if (isDir) FileKind.FOLDER else fileKind(f.name, false),
                )
            }
            .toList()
    }

    // ---------- Категории и поиск (MediaStore) ----------

    private fun queryRaw(
        selection: String?,
        args: Array<String>?,
        sortOrder: String,
        limit: Int?,
    ): List<RawRow> {
        val projection = mutableListOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.MediaColumns.RELATIVE_PATH
        }
        val rows = ArrayList<RawRow>()
        val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
        try {
            context.contentResolver.query(
                filesUri,
                projection.toTypedArray(),
                selection,
                args,
                sortOrder,
            )?.use { cursor ->
                val iData = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val iName = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val iSize = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val iDate = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val iMime = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val iRel = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val mime = if (iMime >= 0 && !cursor.isNull(iMime)) cursor.getString(iMime) else null
                    if (mime == "vnd.android.document/directory") continue
                    val name = if (iName >= 0 && !cursor.isNull(iName)) cursor.getString(iName) else ""
                    var path = if (iData >= 0 && !cursor.isNull(iData)) cursor.getString(iData) else null
                    if (path.isNullOrBlank() && iRel >= 0 && !cursor.isNull(iRel)) {
                        val rel = cursor.getString(iRel).orEmpty()
                        if (rel.isNotBlank() && name.isNotBlank()) {
                            path = "$primaryRoot/$rel$name"
                        }
                    }
                    if (path.isNullOrBlank()) continue
                    val finalName = name.ifBlank { path.substringAfterLast('/') }
                    if (finalName.isBlank()) continue
                    val seconds = if (iDate >= 0 && !cursor.isNull(iDate)) cursor.getLong(iDate) else 0L
                    val size = if (iSize >= 0 && !cursor.isNull(iSize)) cursor.getLong(iSize) else 0L
                    rows += RawRow(
                        path = path,
                        name = finalName,
                        size = size,
                        modified = if (seconds > 0) seconds * 1000L else 0L,
                        mime = mime,
                    )
                    if (limit != null && rows.size >= limit) break
                }
            }
        } catch (_: Throwable) {
            // Нет разрешения или MediaStore недоступен — вернём то, что успели получить.
        }
        return rows
    }

    private fun RawRow.toEntry(): LocalEntry = LocalEntry(
        name = name,
        path = path,
        isDir = false,
        size = size,
        lastModified = modified,
        kind = fileKind(name, false, mime),
    )

    private fun extOrMimeSelection(extensions: List<String>, mimes: List<String>): String {
        val parts = ArrayList<String>()
        for (ext in extensions) {
            parts += "LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) LIKE '%.$ext'"
        }
        for (mime in mimes) {
            parts += "${MediaStore.MediaColumns.MIME_TYPE} = '$mime'"
        }
        return "(" + parts.joinToString(" OR ") + ")"
    }

    fun category(type: CategoryType): List<LocalEntry> {
        val mime = MediaStore.MediaColumns.MIME_TYPE
        val name = MediaStore.MediaColumns.DISPLAY_NAME
        val date = MediaStore.MediaColumns.DATE_MODIFIED
        val selection: String?
        val args: Array<String>?
        val sort: String
        when (type) {
            CategoryType.IMAGES -> {
                selection = "$mime LIKE 'image/%'"
                args = null
                sort = "$name ASC"
            }
            CategoryType.VIDEOS -> {
                selection = "$mime LIKE 'video/%'"
                args = null
                sort = "$name ASC"
            }
            CategoryType.AUDIO -> {
                selection = "$mime LIKE 'audio/%'"
                args = null
                sort = "$name ASC"
            }
            CategoryType.DOCUMENTS -> {
                selection = extOrMimeSelection(
                    listOf("pdf", "doc", "docx", "odt", "rtf", "txt", "md", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "epub", "fb2", "djvu"),
                    listOf(
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "text/plain",
                        "text/csv",
                        "application/rtf",
                    ),
                )
                args = null
                sort = "$name ASC"
            }
            CategoryType.DOWNLOADS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE 'Download/%'"
                    args = null
                } else {
                    val downloadRoot = Environment.getExternalStorageDirectory().absolutePath + "/Download/%"
                    selection = "${MediaStore.MediaColumns.DATA} LIKE ?"
                    args = arrayOf(downloadRoot)
                }
                sort = "$date DESC"
            }
            CategoryType.APK -> {
                selection = extOrMimeSelection(
                    listOf("apk", "apks", "xapk", "aab"),
                    listOf("application/vnd.android.package-archive"),
                )
                args = null
                sort = "$date DESC"
            }
            CategoryType.ARCHIVES -> {
                selection = extOrMimeSelection(
                    listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso"),
                    listOf(
                        "application/zip",
                        "application/x-zip-compressed",
                        "application/x-rar-compressed",
                        "application/vnd.rar",
                        "application/x-7z-compressed",
                        "application/x-tar",
                        "application/gzip",
                        "application/x-bzip2",
                        "application/x-xz",
                    ),
                )
                args = null
                sort = "$date DESC"
            }
            CategoryType.RECENT -> {
                selection = null
                args = null
                sort = "$date DESC"
            }
        }
        val limit = if (type == CategoryType.RECENT) 100 else 1500
        return queryRaw(selection, args, sort, limit)
            .filter { File(it.path).exists() }
            .map { it.toEntry() }
    }

    fun search(query: String, limit: Int = 300): List<LocalEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.length < 2) return emptyList()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val selection = "LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) LIKE ? ESCAPE '\\'"
        return queryRaw(selection, arrayOf("%$escaped%"), "${MediaStore.MediaColumns.DATE_MODIFIED} DESC", limit)
            .map { it.toEntry() }
    }

    // ---------- Заполнение хранилища ----------

    fun storageInfo(root: StorageRoot): StorageInfo {
        synchronized(infoCache) {
            infoCache[root.path]?.let { cached ->
                if (System.currentTimeMillis() - cached.at < 15_000L) return cached.info
            }
        }
        val stat = runCatching { StatFs(root.path) }.getOrNull()
        val total = stat?.totalBytes ?: 0L
        val free = stat?.availableBytes ?: 0L
        val sums = linkedMapOf(
            "Изображения" to 0L,
            "Видео" to 0L,
            "Аудио" to 0L,
            "Документы" to 0L,
            "Архивы" to 0L,
            "Приложения" to 0L,
            "Другое" to 0L,
        )
        val prefix = root.path.trimEnd('/') + "/"
        val rows = queryRaw(null, null, "${MediaStore.MediaColumns.SIZE} DESC", null)
        for (row in rows) {
            if (!row.path.startsWith(prefix)) continue
            val bucket = when (fileKind(row.name, false, row.mime)) {
                FileKind.IMAGE -> "Изображения"
                FileKind.VIDEO -> "Видео"
                FileKind.AUDIO -> "Аудио"
                FileKind.PDF, FileKind.DOCUMENT, FileKind.TEXT, FileKind.SPREADSHEET, FileKind.PRESENTATION, FileKind.CODE -> "Документы"
                FileKind.ARCHIVE -> "Архивы"
                FileKind.APK -> "Приложения"
                else -> "Другое"
            }
            sums[bucket] = (sums[bucket] ?: 0L) + row.size
        }
        val info = StorageInfo(
            root = root,
            totalBytes = total,
            freeBytes = free,
            buckets = sums.filterValues { it > 0L }.map { StorageBucket(it.key, it.value) },
        )
        synchronized(infoCache) { infoCache[root.path] = CachedInfo(System.currentTimeMillis(), info) }
        return info
    }

    // ---------- Свойства ----------

    fun properties(file: File): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Имя" to file.name
        rows += "Путь" to file.absolutePath
        if (file.isDirectory) {
            rows += "Тип" to "Папка"
            var bytes = 0L
            var files = 0
            var dirs = 0
            runCatching {
                file.walkTopDown().forEach { f ->
                    if (f == file) return@forEach
                    if (f.isDirectory) dirs++ else {
                        files++
                        bytes += runCatching { f.length() }.getOrDefault(0L)
                    }
                }
            }
            rows += "Размер" to "${formatBytes(bytes)} ($files файлов, $dirs папок)"
            rows += "Изменён" to formatDate(file.lastModified())
        } else {
            val kind = fileKind(file.name, false)
            val ext = extensionOf(file.name)
            rows += "Тип" to (kind.label + (if (ext.isNotEmpty()) " (.$ext)" else ""))
            rows += "Размер" to formatBytes(file.length())
            rows += "Изменён" to formatDate(file.lastModified())
        }
        rows += "Доступ" to buildString {
            append(if (file.canRead()) "чтение" else "нет чтения")
            append(", ")
            append(if (file.canWrite()) "запись" else "только чтение")
        }
        return rows
    }

    // ---------- Операции с файлами ----------

    fun sizeOf(file: File): Long {
        if (file.isFile) return runCatching { file.length() }.getOrDefault(0L)
        if (!file.isDirectory) return 0L
        var total = 0L
        runCatching {
            file.walkTopDown().forEach { f -> if (f.isFile) total += runCatching { f.length() }.getOrDefault(0L) }
        }
        return total
    }

    private fun copyFile(src: File, target: File, onBytes: (Int) -> Unit) {
        FileInputStream(src).use { input ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    onBytes(read)
                }
            }
        }
    }

    fun copyRecursive(
        src: File,
        destDir: File,
        onBytes: (Int) -> Unit = {},
        onFile: (String) -> Unit = {},
    ): File {
        if (!destDir.exists() && !destDir.mkdirs()) throw IOException("Не удалось создать папку «${destDir.name}»")
        val target = uniqueFileIn(destDir, src.name)
        if (src.isDirectory) {
            if (!target.mkdirs() && !target.isDirectory) throw IOException("Не удалось создать папку «${target.name}»")
            onFile(src.name)
            src.listFiles()?.forEach { child -> copyRecursive(child, target, onBytes, onFile) }
        } else {
            onFile(src.name)
            copyFile(src, target, onBytes)
            runCatching { target.setLastModified(src.lastModified()) }
        }
        return target
    }

    fun moveRecursive(
        src: File,
        destDir: File,
        onBytes: (Int) -> Unit = {},
        onFile: (String) -> Unit = {},
    ): File {
        if (!destDir.exists() && !destDir.mkdirs()) throw IOException("Не удалось создать папку «${destDir.name}»")
        val target = uniqueFileIn(destDir, src.name)
        if (src.renameTo(target)) return target
        val copied = copyRecursive(src, destDir, onBytes, onFile)
        if (!deleteRecursive(src)) throw IOException("Не удалось удалить исходный файл «${src.name}»")
        return copied
    }

    fun deleteRecursive(file: File): Boolean {
        if (!file.exists()) return true
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                if (!deleteRecursive(child)) return false
            }
        }
        return file.delete()
    }

    fun zipFiles(sources: List<File>, zipFile: File, onProgress: (String) -> Unit = {}) {
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zip ->
                val usedNames = HashSet<String>()
                fun putEntry(name: String): Boolean {
                    if (!usedNames.add(name)) return false
                    zip.putNextEntry(ZipEntry(name))
                    return true
                }
                fun addFile(file: File, entryName: String) {
                    var name = entryName
                    var n = 1
                    while (!usedNames.add(name)) {
                        val dot = entryName.lastIndexOf('.')
                        val slash = entryName.lastIndexOf('/')
                        name = if (dot > slash + 1) {
                            "${entryName.substring(0, dot)} ($n)${entryName.substring(dot)}"
                        } else {
                            "$entryName ($n)"
                        }
                        n++
                    }
                    onProgress(file.name)
                    zip.putNextEntry(ZipEntry(name))
                    FileInputStream(file).use { input -> input.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                }
                for (source in sources) {
                    if (!source.exists()) continue
                    if (source.isDirectory) {
                        val base = source.name
                        putEntry("$base/")
                        source.walkTopDown().forEach { f ->
                            if (f == source) return@forEach
                            val rel = f.relativeTo(source).path.replace(File.separatorChar, '/')
                            if (f.isDirectory) {
                                if (putEntry("$base/$rel/")) zip.closeEntry()
                            } else {
                                addFile(f, "$base/$rel")
                            }
                        }
                    } else {
                        addFile(source, source.name)
                    }
                }
            }
        } catch (e: Throwable) {
            zipFile.delete()
            throw e
        }
    }

    fun unzip(zipFile: File, destDir: File, onProgress: (String) -> Unit = {}): File {
        if (!destDir.exists() && !destDir.mkdirs()) throw IOException("Не удалось создать папку «${destDir.name}»")
        val baseName = zipFile.name.removeSuffix(".zip").ifBlank { "Архив" }
        val targetRoot = uniqueFileIn(destDir, baseName)
        if (!targetRoot.mkdirs() && !targetRoot.isDirectory) throw IOException("Не удалось создать папку для распаковки")
        val rootPath = targetRoot.canonicalPath
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\', '/').trimStart('/')
                    if (name.isEmpty()) {
                        zip.closeEntry()
                        continue
                    }
                    val outFile = File(targetRoot, name)
                    val canonical = outFile.canonicalPath
                    if (canonical != rootPath && !canonical.startsWith(rootPath + File.separator)) {
                        zip.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        onProgress(entry.name)
                        FileOutputStream(outFile).use { out -> zip.copyTo(out, 64 * 1024) }
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: Throwable) {
            deleteRecursive(targetRoot)
            throw e
        }
        return targetRoot
    }
}
