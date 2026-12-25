package com.provodnik.app.network

import com.provodnik.app.data.ConnectionStore
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PcRuntime
import com.provodnik.app.data.TransferManager
import com.provodnik.app.data.UiMessenger
import com.provodnik.app.data.UploadQueueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Поддерживает постоянную связь с сохранёнными компьютерами Проводника:
 * каждые ~3,5 с отправляет /api/hello (чтобы ПК видел телефон в сети) и опрашивает
 * очередь «Входящие с ПК». Работает на уровне приложения, пока оно открыто.
 *
 * Здесь же работает оффлайн-очередь отправки на ПК: файлы, выбранные без связи
 * с компьютером, лежат на телефоне и автоматически уходят, как только ПК снова
 * становится доступен.
 */
class PcLinkService(
    private val store: ConnectionStore,
    private val messenger: UiMessenger,
    private val scope: CoroutineScope,
    private val uploads: UploadQueueStore,
    private val transfers: TransferManager,
) {
    private val _runtimes = MutableStateFlow<Map<String, PcRuntime>>(emptyMap())
    val runtimes: StateFlow<Map<String, PcRuntime>> = _runtimes.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val seenInboxIds = ConcurrentHashMap<String, MutableSet<Long>>()
    private val drainLocks = ConcurrentHashMap<String, Mutex>()

    fun start() {
        reload()
    }

    @Synchronized
    fun reload() {
        val connections = store.pcConnections()
        for (conn in connections) {
            val old = _runtimes.value[conn.id]
            if (old != null && old.connection != conn) {
                seenInboxIds.remove(conn.id)
            }
        }
        _runtimes.update { current ->
            connections.associate { conn ->
                val old = current[conn.id]
                conn.id to if (old != null && old.connection == conn) {
                    old
                } else {
                    val cached = store.pcCache(conn.id)
                    PcRuntime(
                        connection = conn,
                        pcName = cached.info?.pcName,
                        info = cached.info,
                        inbox = cached.inbox,
                    )
                }
            }
        }
        val aliveIds = connections.map { it.id }.toSet()
        for (id in jobs.keys.toList()) {
            if (id !in aliveIds) {
                jobs.remove(id)?.cancel()
                seenInboxIds.remove(id)
            }
        }
        for (conn in connections) {
            jobs.remove(conn.id)?.cancel()
            jobs[conn.id] = scope.launch(Dispatchers.IO) { loop(conn.id) }
        }
    }

    @Synchronized
    fun addOrUpdate(connection: PcConnection) {
        store.savePc(connection)
        reload()
    }

    @Synchronized
    fun remove(id: String) {
        store.deletePc(id)
        jobs.remove(id)?.cancel()
        seenInboxIds.remove(id)
        drainLocks.remove(id)
        uploads.removeForConnection(id)
        _runtimes.update { it - id }
    }

    fun markInboxItemDownloaded(connectionId: String, itemId: Long) {
        _runtimes.update { current ->
            val old = current[connectionId] ?: return@update current
            current + (connectionId to old.copy(inbox = old.inbox.filterNot { it.id == itemId }))
        }
    }

    /** Запускает отправку накопленной очереди, если она ещё не отправляется. */
    fun kickUploads(connectionId: String) {
        if (uploads.itemsFor(connectionId).none { it.error == null }) return
        scope.launch(Dispatchers.IO) {
            val lock = drainLocks.computeIfAbsent(connectionId) { Mutex() }
            if (!lock.tryLock()) return@launch
            try {
                drainUploads(connectionId)
            } finally {
                lock.unlock()
            }
        }
    }

    private suspend fun drainUploads(connectionId: String) {
        val queued = uploads.itemsFor(connectionId).filter { it.error == null && File(it.localPath).isFile }
        if (queued.isEmpty()) return
        val connection = store.pcConnection(connectionId) ?: return
        val multiple = queued.size > 1
        val taskId = transfers.start(
            title = if (multiple) "Отправка на ПК: ${queued.size} файл(ов)" else "Отправка на ПК: ${queued.first().name}",
            detail = if (multiple) "Подготовка…" else "Отправка: ${queued.first().name}",
        )
        var sent = 0
        var lastError: String? = null
        var interrupted = false
        for (item in queued) {
            if (store.pcConnection(connectionId) == null) {
                interrupted = true
                break
            }
            val file = File(item.localPath)
            if (!file.isFile) {
                uploads.remove(item.id)
                continue
            }
            transfers.detail(taskId, "Отправка: ${item.name}")
            try {
                file.inputStream().use { input ->
                    PcLinkClient.upload(connection, item.dir, item.name, input, file.length()) { done, total ->
                        transfers.progress(taskId, done, total, "Отправка: ${item.name}")
                    }
                }
                uploads.remove(item.id)
                sent++
            } catch (error: PcLinkException) {
                lastError = error.message
                if (error.status == null || error.status == 403) {
                    // Нет связи или устарел код: файл остаётся в очереди до следующего подключения.
                    interrupted = true
                    break
                }
                val firstFailure = uploads.itemsFor(connectionId).firstOrNull { it.id == item.id }?.error == null
                uploads.markError(item.id, error.message ?: "Ошибка отправки")
                if (firstFailure) {
                    messenger.show("Не удалось отправить «${item.name}»: ${error.message}")
                }
            } catch (error: Throwable) {
                lastError = error.message ?: "Ошибка сети"
                interrupted = true
                break
            }
        }
        val waiting = uploads.itemsFor(connectionId).count { it.error == null }
        when {
            interrupted && sent == 0 -> {
                transfers.finish(taskId, "Файлы останутся в очереди до подключения")
            }
            interrupted -> {
                transfers.finish(taskId, "Отправлено: $sent. Остальные файлы останутся в очереди")
                messenger.show("Отправлено на ПК: $sent. Остальные файлы в очереди до подключения")
            }
            waiting > 0 -> {
                transfers.finish(taskId, lastError ?: "Файлы остаются в очереди")
            }
            sent > 0 -> {
                transfers.finish(taskId)
                messenger.show("Отправлено на ПК: $sent")
            }
            else -> {
                transfers.finish(taskId, lastError ?: "Не удалось отправить файлы")
            }
        }
    }

    private suspend fun loop(connectionId: String) {
        while (currentCoroutineContext().isActive) {
            val connection = store.pcConnection(connectionId) ?: break
            var nextDelay = 3500L
            try {
                val deviceId = store.deviceId
                val deviceName = store.deviceName
                val info = PcLinkClient.hello(connection, deviceId, deviceName)
                val inbox = PcLinkClient.inbox(connection, deviceId)
                store.savePcInfo(connectionId, info)
                store.savePcInbox(connectionId, inbox)
                val seen = seenInboxIds.getOrPut(connectionId) {
                    Collections.synchronizedSet(store.pcCache(connectionId).seenInboxIds.toMutableSet())
                }
                val fresh = inbox.filter { item -> synchronized(seen) { item.id !in seen } }
                if (fresh.isNotEmpty()) {
                    synchronized(seen) { seen.addAll(fresh.map { it.id }) }
                    store.savePcSeenInboxIds(connectionId, synchronized(seen) { seen.toSet() })
                    messenger.show(
                        if (fresh.size == 1) {
                            "С компьютера «${info.pcName}» пришёл файл «${fresh.first().name}». Откройте «Сеть» → «${info.pcName}» → «Входящие с ПК»."
                        } else {
                            "С компьютера «${info.pcName}» пришло файлов: ${fresh.size}. Откройте «Сеть» → «${info.pcName}» → «Входящие с ПК»."
                        },
                    )
                }
                val runtime = PcRuntime(
                    connection = connection,
                    online = true,
                    authError = false,
                    pcName = info.pcName,
                    info = info,
                    inbox = inbox,
                    lastSeen = System.currentTimeMillis(),
                )
                _runtimes.update { current ->
                    if (connectionId !in current) current else current + (connectionId to runtime)
                }
                kickUploads(connectionId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: com.provodnik.app.network.PcLinkException) {
                val auth = error.status == 403
                _runtimes.update { current ->
                    val old = current[connectionId] ?: return@update current
                    current + (connectionId to old.copy(connection = connection, online = false, authError = auth))
                }
                nextDelay = if (auth) 9000L else 3500L
            } catch (_: Throwable) {
                _runtimes.update { current ->
                    val old = current[connectionId] ?: return@update current
                    current + (connectionId to old.copy(connection = connection, online = false))
                }
            }
            delay(nextDelay)
        }
        jobs.remove(connectionId)
    }
}
