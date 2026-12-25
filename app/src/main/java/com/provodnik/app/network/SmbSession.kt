package com.provodnik.app.network

import com.provodnik.app.data.FileKind
import com.provodnik.app.data.SmbConnection
import com.provodnik.app.data.SmbEntry
import com.provodnik.app.data.fileKind
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.OutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Properties

class SmbConnectionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Обёртка над jcifs-ng для работы с сетевыми папками SMB (SMB1/SMB2/SMB3).
 * Пути внутри сессии — относительные от ресурса (share) и basePath из настроек.
 */
class SmbSession(val config: SmbConnection) : Closeable {
    private var context: CIFSContext? = null

    private fun ctx(): CIFSContext {
        context?.let { return it }
        val props = Properties()
        props.setProperty("jcifs.smb.client.enableSMB2", "true")
        props.setProperty("jcifs.smb.client.disableSMB1", "false")
        props.setProperty("jcifs.smb.client.minVersion", "SMB1")
        props.setProperty("jcifs.smb.client.maxVersion", "SMB311")
        props.setProperty("jcifs.smb.client.connTimeout", "12000")
        props.setProperty("jcifs.smb.client.responseTimeout", "15000")
        props.setProperty("jcifs.smb.client.soTimeout", "20000")
        val base = BaseContext(PropertyConfiguration(props))
        val user = config.user.trim()
        val pass = config.password
        val domain = config.domain.trim()
        val created = if (user.isEmpty() && pass.isEmpty()) {
            base
        } else {
            base.withCredentials(NtlmPasswordAuthenticator(domain, user, pass))
        }
        context = created
        return created
    }

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun encodePath(path: String): String = path.trim('/')
        .split('/')
        .filter { it.isNotEmpty() }
        .joinToString("/") { encodeSegment(it) }

    fun baseUrl(): String {
        val hostPart = if (config.port != 445 && config.port in 1..65535) "${config.host}:${config.port}" else config.host
        val share = encodePath(config.share)
        val base = encodePath(config.basePath)
        return buildString {
            append("smb://").append(hostPart).append('/').append(share)
            if (base.isNotEmpty()) append('/').append(base)
        }
    }

    fun urlFor(relPath: String): String {
        val encoded = encodePath(relPath)
        return if (encoded.isEmpty()) baseUrl() else baseUrl() + "/" + encoded
    }

    private fun dirUrl(relPath: String): String = urlFor(relPath).trimEnd('/') + "/"

    private fun joinRel(dir: String, name: String): String = if (dir.isEmpty()) name else "$dir/$name"

    private fun exists(relPath: String): Boolean = runCatching {
        SmbFile(urlFor(relPath), ctx()).exists()
    }.getOrDefault(false)

    suspend fun test() = withContext(Dispatchers.IO) {
        try {
            val dir = SmbFile(dirUrl(""), ctx())
            if (!dir.exists()) throw SmbConnectionException("Сетевая папка «${config.share}» не найдена")
            dir.listFiles()
            Unit
        } catch (e: SmbConnectionException) {
            throw e
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    suspend fun list(relPath: String): List<SmbEntry> = withContext(Dispatchers.IO) {
        try {
            val dir = SmbFile(dirUrl(relPath), ctx())
            val children = dir.listFiles() ?: emptyArray()
            children.mapNotNull { child ->
                val name = child.name.trimEnd('/')
                if (name.isEmpty() || name == "." || name == "..") return@mapNotNull null
                val isDir = runCatching { child.isDirectory }.getOrDefault(false)
                val size = if (isDir) 0L else runCatching { child.length() }.getOrDefault(0L)
                val modified = runCatching { child.lastModified() }.getOrDefault(0L)
                SmbEntry(
                    name = name,
                    relPath = joinRel(relPath, name),
                    isDir = isDir,
                    size = size,
                    lastModified = modified,
                    kind = if (isDir) FileKind.FOLDER else fileKind(name, false),
                )
            }
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    suspend fun download(
        relPath: String,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        downloadBlocking(relPath, out, onProgress)
    }

    /** Блокирующая версия для использования внутри колбэка записи файла (DownloadsSaver). */
    fun downloadBlocking(
        relPath: String,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) {
        try {
            val file = SmbFile(urlFor(relPath), ctx())
            val total = runCatching { file.length() }.getOrDefault(-1L)
            var done = 0L
            file.openInputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
            out.flush()
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    private fun uniqueRemoteName(dirRel: String, desired: String): String {
        if (!exists(joinRel(dirRel, desired))) return desired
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
            if (!exists(joinRel(dirRel, candidate))) return candidate
            n++
        }
    }

    suspend fun upload(
        dirRel: String,
        name: String,
        input: java.io.InputStream,
        size: Long,
        onProgress: (Long, Long) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        try {
            val finalName = uniqueRemoteName(dirRel, name)
            val target = SmbFile(urlFor(joinRel(dirRel, finalName)), ctx())
            var done = 0L
            target.openOutputStream(false).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    done += read
                    onProgress(done, size)
                }
                out.flush()
            }
            finalName
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    suspend fun mkdir(dirRel: String, name: String) = withContext(Dispatchers.IO) {
        try {
            if (exists(joinRel(dirRel, name))) throw SmbConnectionException("Папка «$name» уже существует")
            val target = SmbFile(dirUrl(joinRel(dirRel, name)), ctx())
            target.mkdir()
            if (!exists(joinRel(dirRel, name))) throw SmbConnectionException("Не удалось создать папку «$name»")
        } catch (e: SmbConnectionException) {
            throw e
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    private fun deleteInternal(relPath: String) {
        val pathUrl = urlFor(relPath)
        val file = SmbFile(pathUrl, ctx())
        val isDir = runCatching { file.isDirectory }.getOrDefault(false)
        if (isDir) {
            val dir = SmbFile(dirUrl(relPath), ctx())
            dir.listFiles()?.forEach { child ->
                val childName = child.name.trimEnd('/')
                if (childName.isNotEmpty()) deleteInternal(joinRel(relPath, childName))
            }
        }
        file.delete()
        if (file.exists()) {
            throw SmbConnectionException("Не удалось удалить «${relPath.substringAfterLast('/')}»")
        }
    }

    suspend fun delete(relPath: String) = withContext(Dispatchers.IO) {
        try {
            deleteInternal(relPath)
        } catch (e: SmbConnectionException) {
            throw e
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    suspend fun rename(relPath: String, newName: String) = withContext(Dispatchers.IO) {
        try {
            val parent = relPath.substringBeforeLast('/', "")
            if (exists(joinRel(parent, newName))) {
                throw SmbConnectionException("Объект с именем «$newName» уже существует")
            }
            val rawUrl = urlFor(relPath)
            val isDir = runCatching { SmbFile(rawUrl, ctx()).isDirectory }.getOrDefault(false)
            val src = SmbFile(if (isDir) rawUrl.trimEnd('/') + "/" else rawUrl, ctx())
            val dstUrl = urlFor(joinRel(parent, newName))
            val dst = SmbFile(if (isDir) dstUrl.trimEnd('/') + "/" else dstUrl, ctx())
            src.renameTo(dst, true)
        } catch (e: SmbConnectionException) {
            throw e
        } catch (e: Throwable) {
            throw mapSmbError(e)
        }
    }

    override fun close() {
        runCatching { context?.close() }
        context = null
    }

    private fun mapSmbError(error: Throwable): SmbConnectionException {
        if (error is SmbConnectionException) return error
        val raw = (error.message ?: "").lowercase()
        val text = when {
            error is SmbAuthException || raw.contains("logon failure") -> "Неверный логин или пароль"
            error is UnknownHostException || raw.contains("unknown host") -> "Сервер не найден. Проверьте адрес"
            error is ConnectException || raw.contains("connection refused") -> "Не удалось подключиться. Проверьте, что сервер доступен по Wi-Fi и порт 445 открыт"
            error is SocketTimeoutException || raw.contains("timed out") || raw.contains("timeout") -> "Сервер не отвечает"
            raw.contains("access is denied") || raw.contains("access denied") -> "Доступ запрещён"
            raw.contains("not found") || raw.contains("cannot find") || raw.contains("no such file") -> "Папка или файл не найдены"
            else -> error.message?.takeIf { it.isNotBlank() }?.let { "Ошибка сетевой папки: $it" } ?: "Ошибка сетевой папки"
        }
        return SmbConnectionException(text, error)
    }
}
