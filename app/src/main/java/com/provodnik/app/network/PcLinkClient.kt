package com.provodnik.app.network

import com.provodnik.app.data.FileKind
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PcInboxItem
import com.provodnik.app.data.PcInfo
import com.provodnik.app.data.PcList
import com.provodnik.app.data.PcRoot
import com.provodnik.app.data.RemoteEntry
import com.provodnik.app.data.fileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class PcLinkException(message: String, val status: Int? = null) : Exception(message)

/**
 * Клиент протокола обмена с десктопным Проводником (phone_link.rs).
 * Использует те же эндпоинты, что и веб-версия: /api/hello, /api/list, /api/download,
 * /api/upload, /api/inbox, /api/outbox/file.
 */
object PcLinkClient {
    private const val CONNECT_TIMEOUT = 5000
    private const val READ_TIMEOUT = 30000
    private const val UPLOAD_READ_TIMEOUT = 180000

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun buildUrl(
        conn: PcConnection,
        endpoint: String,
        params: Map<String, String?> = emptyMap(),
    ): URL {
        val base = conn.baseUrl.trimEnd('/')
        val query = buildString {
            append("token=").append(encode(conn.token))
            for ((key, value) in params) {
                if (value != null) append('&').append(encode(key)).append('=').append(encode(value))
            }
        }
        return URL("$base$endpoint?$query")
    }

    private fun open(url: URL, method: String, readTimeout: Int = READ_TIMEOUT): HttpURLConnection {
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT
        connection.readTimeout = readTimeout
        connection.useCaches = false
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/json")
        return connection
    }

    private fun errorFor(connection: HttpURLConnection, status: Int): PcLinkException {
        val body = runCatching {
            connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        val serverMessage = runCatching {
            body?.let { JSONObject(it).optString("error") }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        val message = when {
            status == 403 -> "Неверный код подключения"
            serverMessage != null -> serverMessage
            status == 404 -> "Не найдено на компьютере"
            else -> "Ошибка связи с компьютером (код $status)"
        }
        return PcLinkException(message, status)
    }

    private fun mapError(error: Throwable): PcLinkException = when (error) {
        is PcLinkException -> error
        is java.net.SocketTimeoutException -> PcLinkException(
            "Компьютер не отвечает. Проверьте, что Проводник запущен, а устройства в одной сети Wi-Fi.",
        )
        is java.net.ConnectException -> PcLinkException(
            "Не удалось подключиться к компьютеру. Проверьте адрес, что Проводник запущен и доступ разрешён брандмауэром Windows.",
        )
        is java.net.UnknownHostException -> PcLinkException("Адрес компьютера не найден")
        else -> PcLinkException(error.message?.takeIf { it.isNotBlank() } ?: "Ошибка сети")
    }

    private fun requestJson(
        url: URL,
        method: String = "GET",
        readTimeout: Int = READ_TIMEOUT,
        writeBody: ((HttpURLConnection) -> Unit)? = null,
    ): JSONObject {
        val connection = open(url, method, readTimeout)
        try {
            if (writeBody != null) {
                connection.doOutput = true
                writeBody(connection)
            }
            val status = connection.responseCode
            if (status !in 200..299) throw errorFor(connection, status)
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)
            if (!json.optBoolean("ok", true)) {
                throw PcLinkException(json.optString("error").ifBlank { "Ошибка компьютера" })
            }
            return json
        } catch (error: PcLinkException) {
            throw error
        } catch (error: Throwable) {
            throw mapError(error)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun hello(conn: PcConnection, deviceId: String, deviceName: String): PcInfo =
        withContext(Dispatchers.IO) {
            val json = requestJson(
                buildUrl(conn, "/api/hello", mapOf("id" to deviceId, "name" to deviceName)),
            )
            val roots = ArrayList<PcRoot>()
            json.optJSONArray("roots")?.let { array ->
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val path = obj.optString("path")
                    if (path.isNotBlank()) roots += PcRoot(obj.optString("name").ifBlank { path }, path)
                }
            }
            PcInfo(
                pcName = json.optString("pc_name").ifBlank { "Компьютер" },
                receiveDir = json.optString("receive_dir"),
                home = json.optString("home"),
                roots = roots,
                pcId = json.optString("pc_id"),
            )
        }

    suspend fun list(conn: PcConnection, path: String): PcList = withContext(Dispatchers.IO) {
        val json = requestJson(buildUrl(conn, "/api/list", mapOf("path" to path)))
        val entries = ArrayList<RemoteEntry>()
        json.optJSONArray("entries")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name")
                val itemPath = obj.optString("path")
                if (name.isBlank() || itemPath.isBlank()) continue
                val isDir = obj.optBoolean("is_dir", false)
                entries += RemoteEntry(
                    name = name,
                    path = itemPath,
                    isDir = isDir,
                    size = if (isDir) 0L else obj.optLong("size", 0L),
                    kind = if (isDir) FileKind.FOLDER else fileKind(name, false),
                )
            }
        }
        PcList(
            path = json.optString("path").ifBlank { path },
            parent = json.optString("parent").takeIf { it.isNotBlank() },
            entries = entries,
        )
    }

    suspend fun inbox(conn: PcConnection, deviceId: String): List<PcInboxItem> =
        withContext(Dispatchers.IO) {
            val json = requestJson(
                buildUrl(conn, "/api/inbox", mapOf("device" to deviceId)),
            )
            val items = ArrayList<PcInboxItem>()
            json.optJSONArray("items")?.let { array ->
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    if (name.isBlank()) continue
                    items += PcInboxItem(obj.optLong("id"), name, obj.optLong("size"))
                }
            }
            items
        }

    suspend fun download(
        conn: PcConnection,
        remotePath: String,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        downloadBlocking(conn, remotePath, out, onProgress)
    }

    suspend fun downloadOutbox(
        conn: PcConnection,
        deviceId: String,
        itemId: Long,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        downloadOutboxBlocking(conn, deviceId, itemId, out, onProgress)
    }

    /** Блокирующая версия для использования внутри колбэка записи файла (DownloadsSaver). */
    fun downloadBlocking(
        conn: PcConnection,
        remotePath: String,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) {
        streamGet(buildUrl(conn, "/api/download", mapOf("path" to remotePath)), out, onProgress)
    }

    fun downloadOutboxBlocking(
        conn: PcConnection,
        deviceId: String,
        itemId: Long,
        out: OutputStream,
        onProgress: (Long, Long) -> Unit,
    ) {
        streamGet(
            buildUrl(conn, "/api/outbox/file", mapOf("id" to itemId.toString(), "device" to deviceId)),
            out,
            onProgress,
        )
    }

    private fun streamGet(url: URL, out: OutputStream, onProgress: (Long, Long) -> Unit) {
        val connection = open(url, "GET")
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw errorFor(connection, status)
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: -1L
            var done = 0L
            connection.inputStream.use { input ->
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
        } catch (error: PcLinkException) {
            throw error
        } catch (error: Throwable) {
            throw mapError(error)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun upload(
        conn: PcConnection,
        dir: String,
        name: String,
        input: InputStream,
        size: Long,
        onProgress: (Long, Long) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val url = buildUrl(conn, "/api/upload", mapOf("dir" to dir, "name" to name))
        val connection = open(url, "PUT", UPLOAD_READ_TIMEOUT)
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            if (size >= 0) connection.setFixedLengthStreamingMode(size) else connection.setChunkedStreamingMode(64 * 1024)
            connection.outputStream.use { out ->
                var done = 0L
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
            val status = connection.responseCode
            if (status !in 200..299) throw errorFor(connection, status)
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(text)
            if (!json.optBoolean("ok", true)) {
                throw PcLinkException(json.optString("error").ifBlank { "Ошибка загрузки" })
            }
            json.optString("name").ifBlank { name }
        } catch (error: PcLinkException) {
            throw error
        } catch (error: Throwable) {
            throw mapError(error)
        } finally {
            connection.disconnect()
        }
    }
}
