package com.provodnik.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Локальная очередь файлов на отправку в Проводник на ПК.
 * Файлы копируются в приватную папку приложения и переживают перезапуск,
 * а отправляются автоматически, как только появляется связь с компьютером.
 *
 * Очередь привязана к постоянному pc_id компьютера (из /api/hello), а не к
 * записи подключения: смена IP, порта или кода подключения не отрывает файлы
 * от ПК, а удаление подключения не удаляет файлы.
 */
class UploadQueueStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("provodnik_prefs", Context.MODE_PRIVATE)
    private val queueDir = File(appContext.filesDir, "upload_queue")
    private val lock = Any()

    private val _pending = MutableStateFlow<List<PendingUpload>>(emptyList())
    val pending: StateFlow<List<PendingUpload>> = _pending.asStateFlow()

    init {
        val loaded = load()
        _pending.value = loaded
        persist(loaded)
    }

    fun items(): List<PendingUpload> = _pending.value

    fun itemsFor(connection: PcConnection): List<PendingUpload> =
        _pending.value.filter { belongsTo(it, connection) }

    /** Относится ли файл из очереди к этому подключению (по pc_id или по id записи). */
    fun belongsTo(item: PendingUpload, connection: PcConnection): Boolean {
        if (item.pcId.isNotBlank() && connection.pcId.isNotBlank() && item.pcId == connection.pcId) return true
        return item.connectionId == connection.id || item.pcId == connection.id
    }

    /**
     * Переносит старые записи очереди (привязанные только к connectionId) на
     * только что полученный pc_id компьютера и обновляет привязку к connectionId.
     */
    fun rebind(connection: PcConnection, pcId: String) {
        if (pcId.isBlank()) return
        synchronized(lock) {
            var changed = false
            val next = _pending.value.map { item ->
                val belongs = item.pcId == pcId ||
                    item.pcId == connection.id ||
                    (item.pcId.isBlank() && item.connectionId == connection.id)
                if (belongs && (item.pcId != pcId || item.connectionId != connection.id)) {
                    changed = true
                    item.copy(pcId = pcId, connectionId = connection.id)
                } else {
                    item
                }
            }
            if (changed) {
                _pending.value = next
                persist(next)
            }
        }
    }

    fun enqueueFromUri(
        connectionId: String,
        pcId: String,
        dir: String,
        uri: Uri,
        name: String,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): PendingUpload {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IOException("Не удалось открыть файл")
        return input.use { enqueueStream(connectionId, pcId, dir, name, it, -1L, onProgress) }
    }

    fun enqueueFromFile(
        connectionId: String,
        pcId: String,
        dir: String,
        file: File,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): PendingUpload {
        if (!file.isFile) throw IOException("Файл не найден: ${file.name}")
        return file.inputStream().use {
            enqueueStream(connectionId, pcId, dir, file.name, it, file.length(), onProgress)
        }
    }

    private fun enqueueStream(
        connectionId: String,
        pcId: String,
        dir: String,
        name: String,
        input: InputStream,
        declaredSize: Long,
        onProgress: ((Long, Long) -> Unit)?,
    ): PendingUpload {
        queueDir.mkdirs()
        val id = UUID.randomUUID().toString().replace("-", "")
        val target = File(queueDir, "$id.bin")
        var copied = 0L
        try {
            FileOutputStream(target).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    copied += read
                    onProgress?.invoke(copied, declaredSize)
                }
                out.flush()
            }
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
        val item = PendingUpload(
            id = id,
            connectionId = connectionId,
            dir = dir,
            name = name.ifBlank { target.name },
            size = copied,
            localPath = target.absolutePath,
            createdAt = System.currentTimeMillis(),
            error = null,
            pcId = pcId,
        )
        synchronized(lock) {
            val next = _pending.value + item
            _pending.value = next
            persist(next)
        }
        return item
    }

    fun remove(id: String) {
        var removed: PendingUpload? = null
        synchronized(lock) {
            val current = _pending.value.firstOrNull { it.id == id } ?: return
            removed = current
            val next = _pending.value.filterNot { it.id == id }
            _pending.value = next
            persist(next)
        }
        removed?.let { runCatching { File(it.localPath).delete() } }
    }

    fun removeForConnection(connectionId: String) {
        var removed: List<PendingUpload> = emptyList()
        synchronized(lock) {
            removed = _pending.value.filter { it.connectionId == connectionId }
            if (removed.isEmpty()) return
            val next = _pending.value.filterNot { it.connectionId == connectionId }
            _pending.value = next
            persist(next)
        }
        removed.forEach { runCatching { File(it.localPath).delete() } }
    }

    fun markError(id: String, error: String?) {
        synchronized(lock) {
            val current = _pending.value.firstOrNull { it.id == id } ?: return
            if (current.error == error) return
            val next = _pending.value.map { if (it.id == id) it.copy(error = error) else it }
            _pending.value = next
            persist(next)
        }
    }

    fun clearError(id: String) = markError(id, null)

    private fun load(): List<PendingUpload> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = ArrayList<PendingUpload>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optString("id")
            val localPath = obj.optString("localPath")
            if (id.isBlank() || localPath.isBlank()) continue
            val file = File(localPath)
            if (!file.isFile) continue
            result += PendingUpload(
                id = id,
                connectionId = obj.optString("connectionId"),
                dir = obj.optString("dir"),
                name = obj.optString("name").ifBlank { file.name },
                size = file.length(),
                localPath = localPath,
                createdAt = obj.optLong("createdAt"),
                error = obj.optString("error").takeIf { it.isNotBlank() },
                pcId = obj.optString("pc_id"),
            )
        }
        return result
    }

    private fun persist(items: List<PendingUpload>) {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("connectionId", item.connectionId)
                    .put("pc_id", item.pcId)
                    .put("dir", item.dir)
                    .put("name", item.name)
                    .put("size", item.size)
                    .put("localPath", item.localPath)
                    .put("createdAt", item.createdAt)
                    .put("error", item.error ?: ""),
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val KEY = "pc_upload_queue"
    }
}
