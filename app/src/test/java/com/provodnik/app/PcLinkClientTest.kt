package com.provodnik.app

import com.provodnik.app.data.FileKind
import com.provodnik.app.data.PcConnection
import com.provodnik.app.network.PcLinkClient
import com.provodnik.app.network.PcLinkException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Минимальный HTTP-сервер для теста без зависимостей от JDK-модулей и Android.
 */
private class MiniHttpServer(private val handler: (Request) -> Response) {
    data class Request(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val body: ByteArray,
    )

    data class Response(val status: Int, val contentType: String, val body: ByteArray)

    private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val thread = Thread { acceptLoop() }.apply { isDaemon = true }

    val port: Int get() = serverSocket.localPort

    fun start() = thread.start()

    fun stop() {
        runCatching { serverSocket.close() }
    }

    private fun acceptLoop() {
        while (!serverSocket.isClosed) {
            val socket = try {
                serverSocket.accept()
            } catch (_: Throwable) {
                break
            }
            try {
                socket.use { handleClient(it) }
            } catch (_: Throwable) {
                // Тест завершится по проверкам, а не по сетевой ошибке сервера.
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(' ')
        if (parts.size < 2) return
        val method = parts[0]
        val target = parts[1]
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val index = line.indexOf(':')
            if (index > 0) {
                headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        val body = if (contentLength > 0) {
            val data = ByteArray(contentLength)
            var offset = 0
            while (offset < data.size) {
                val read = input.read(data, offset, data.size - offset)
                if (read < 0) break
                offset += read
            }
            data
        } else {
            ByteArray(0)
        }
        val question = target.indexOf('?')
        val rawPath = if (question >= 0) target.substring(0, question) else target
        val rawQuery = if (question >= 0) target.substring(question + 1) else ""
        val query = rawQuery.split('&').filter { it.isNotEmpty() }.associate { part ->
            val index = part.indexOf('=')
            val key = if (index >= 0) URLDecoder.decode(part.substring(0, index), "UTF-8") else part
            val value = if (index >= 0) URLDecoder.decode(part.substring(index + 1), "UTF-8") else ""
            key to value
        }
        val response = handler(Request(method, rawPath, query, body))
        val statusText = when (response.status) {
            200 -> "OK"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Error"
        }
        val out = socket.getOutputStream()
        val header = buildString {
            append("HTTP/1.1 ").append(response.status).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(response.contentType).append("\r\n")
            append("Content-Length: ").append(response.body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(response.body)
        out.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val builder = StringBuilder()
        var previous = -1
        while (true) {
            val byte = input.read()
            if (byte < 0) return if (builder.isEmpty()) null else builder.toString()
            if (byte == '\n'.code) {
                if (previous == '\r'.code && builder.isNotEmpty()) builder.setLength(builder.length - 1)
                return builder.toString()
            }
            builder.append(byte.toChar())
            previous = byte
        }
    }
}

/**
 * Проверяет клиент протокола обмена с десктопным Проводником на локальном HTTP-сервере,
 * повторяющем контракт phone_link.rs (query token, JSON-ответы, PUT-загрузка, файловые потоки).
 */
class PcLinkClientTest {
    private lateinit var server: MiniHttpServer
    private var port = 0
    private val token = "TESTCODE"
    private val uploaded = CopyOnWriteArrayList<Triple<String, String, ByteArray>>()
    private val outboxRequests = CopyOnWriteArrayList<Long>()
    private val downloads = CopyOnWriteArrayList<String>()
    private val downloadBody = "hello-from-pc-12345".toByteArray()

    private fun jsonEscape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun json(status: Int, text: String) = MiniHttpServer.Response(
        status = status,
        contentType = "application/json; charset=utf-8",
        body = text.toByteArray(Charsets.UTF_8),
    )

    private fun bytes(data: ByteArray) = MiniHttpServer.Response(
        status = 200,
        contentType = "application/octet-stream",
        body = data,
    )

    private fun handle(request: MiniHttpServer.Request): MiniHttpServer.Response {
        val params = request.query
        if (params["token"] != token) {
            return json(403, """{"ok":false,"error":"Неверный код подключения"}""")
        }
        return when (request.path) {
            "/api/hello" -> json(
                200,
                """{"ok":true,"pc_name":"Тестовый ПК","receive_dir":"C:\\Users\\Test\\Downloads\\Provodnik","home":"C:\\Users\\Test","roots":[{"name":"Домашняя","path":"C:\\Users\\Test"},{"name":"Диск C:","path":"C:\\"}]}""",
            )
            "/api/list" -> {
                val p = jsonEscape(params["path"].orEmpty())
                json(
                    200,
                    """{"ok":true,"path":"$p","parent":"C:\\Users\\Test","entries":[{"name":"Папка","path":"$p\\Папка","is_dir":true,"size":0},{"name":"файл.txt","path":"$p\\файл.txt","is_dir":false,"size":42}]}""",
                )
            }
            "/api/inbox" -> json(
                200,
                """{"ok":true,"items":[{"id":7,"name":"с ПК.pdf","size":123}]}""",
            )
            "/api/download" -> {
                downloads += params["path"].orEmpty()
                bytes(downloadBody)
            }
            "/api/outbox/file" -> {
                outboxRequests += params["id"]?.toLongOrNull() ?: -1L
                bytes("inbox-file".toByteArray())
            }
            "/api/upload" -> {
                uploaded += Triple(params["dir"].orEmpty(), params["name"].orEmpty(), request.body)
                val name = jsonEscape(params["name"].orEmpty())
                json(200, """{"ok":true,"name":"$name","path":"x","size":${request.body.size}}""")
            }
            else -> json(404, """{"ok":false,"error":"Неизвестный запрос"}""")
        }
    }

    @Before
    fun setUp() {
        server = MiniHttpServer(::handle)
        server.start()
        port = server.port
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun protocolRoundTrip_worksWithMockDesktopServer() = runBlocking {
        val connection = PcConnection("id", "Тест", "http://127.0.0.1:$port/", token)

        val info = PcLinkClient.hello(connection, "dev1", "Мой телефон")
        assertEquals("Тестовый ПК", info.pcName)
        assertEquals("C:\\Users\\Test\\Downloads\\Provodnik", info.receiveDir)
        assertEquals(2, info.roots.size)
        assertEquals("Домашняя", info.roots[0].name)

        val list = PcLinkClient.list(connection, info.receiveDir)
        assertEquals(info.receiveDir, list.path)
        assertEquals("C:\\Users\\Test", list.parent)
        assertEquals(2, list.entries.size)
        assertTrue(list.entries[0].isDir)
        assertEquals(FileKind.FOLDER, list.entries[0].kind)
        assertEquals("файл.txt", list.entries[1].name)
        assertEquals(42L, list.entries[1].size)
        assertEquals(FileKind.TEXT, list.entries[1].kind)

        val inbox = PcLinkClient.inbox(connection, "dev1")
        assertEquals(1, inbox.size)
        assertEquals("с ПК.pdf", inbox[0].name)
        assertEquals(123L, inbox[0].size)

        val payload = "привет с телефона".toByteArray()
        val uploadedName = PcLinkClient.upload(
            connection,
            info.receiveDir,
            "отчёт.txt",
            payload.inputStream(),
            payload.size.toLong(),
        ) { _, _ -> }
        assertEquals("отчёт.txt", uploadedName)
        assertEquals(1, uploaded.size)
        assertEquals(info.receiveDir, uploaded[0].first)
        assertEquals("отчёт.txt", uploaded[0].second)
        assertArrayEquals(payload, uploaded[0].third)

        val output = ByteArrayOutputStream()
        var lastDone = 0L
        var lastTotal = 0L
        PcLinkClient.download(connection, info.receiveDir + "\\файл.txt", output) { done, total ->
            lastDone = done
            lastTotal = total
        }
        assertArrayEquals(downloadBody, output.toByteArray())
        assertEquals(downloadBody.size.toLong(), lastDone)
        assertEquals(downloadBody.size.toLong(), lastTotal)
        assertTrue(downloads.single().endsWith("файл.txt"))

        val outboxOutput = ByteArrayOutputStream()
        PcLinkClient.downloadOutbox(connection, "dev1", 7, outboxOutput) { _, _ -> }
        assertEquals("inbox-file", outboxOutput.toString("UTF-8"))
        assertEquals(listOf(7L), outboxRequests.toList())
    }

    @Test
    fun wrongToken_isReportedAs403() = runBlocking {
        val connection = PcConnection("id", "Тест", "http://127.0.0.1:$port/", "WRONG")
        val error = try {
            PcLinkClient.hello(connection, "dev1", "Телефон")
            null
        } catch (e: PcLinkException) {
            e
        }
        assertNotNull(error)
        assertEquals(403, error!!.status)
        assertEquals("Неверный код подключения", error.message)
    }
}
