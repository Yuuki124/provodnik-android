package com.provodnik.app.network

import com.provodnik.app.data.ConnectionStore
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PcRuntime
import com.provodnik.app.data.UiMessenger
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
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Поддерживает постоянную связь с сохранёнными компьютерами Проводника:
 * каждые ~3,5 с отправляет /api/hello (чтобы ПК видел телефон в сети) и опрашивает
 * очередь «Входящие с ПК». Работает на уровне приложения, пока оно открыто.
 */
class PcLinkService(
    private val store: ConnectionStore,
    private val messenger: UiMessenger,
    private val scope: CoroutineScope,
) {
    private val _runtimes = MutableStateFlow<Map<String, PcRuntime>>(emptyMap())
    val runtimes: StateFlow<Map<String, PcRuntime>> = _runtimes.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val seenInboxIds = ConcurrentHashMap<String, MutableSet<Long>>()
    private val inboxInitialized = ConcurrentHashMap<String, Boolean>()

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
                inboxInitialized.remove(conn.id)
            }
        }
        _runtimes.update { current ->
            connections.associate { conn ->
                val old = current[conn.id]
                conn.id to if (old != null && old.connection == conn) old else PcRuntime(connection = conn)
            }
        }
        val aliveIds = connections.map { it.id }.toSet()
        for (id in jobs.keys.toList()) {
            if (id !in aliveIds) {
                jobs.remove(id)?.cancel()
                seenInboxIds.remove(id)
                inboxInitialized.remove(id)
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
        inboxInitialized.remove(id)
        _runtimes.update { it - id }
    }

    fun markInboxItemDownloaded(connectionId: String, itemId: Long) {
        _runtimes.update { current ->
            val old = current[connectionId] ?: return@update current
            current + (connectionId to old.copy(inbox = old.inbox.filterNot { it.id == itemId }))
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
                val seen = seenInboxIds.getOrPut(connectionId) { Collections.synchronizedSet(HashSet()) }
                val initialized = inboxInitialized[connectionId] == true
                if (initialized) {
                    val fresh = inbox.filter { item -> synchronized(seen) { item.id !in seen } }
                    if (fresh.isNotEmpty()) {
                        messenger.show(
                            "С компьютера «${info.pcName}» пришло файлов: ${fresh.size}. Откройте «Сеть» → «${info.pcName}» → «Входящие с ПК».",
                        )
                    }
                }
                synchronized(seen) { seen.addAll(inbox.map { it.id }) }
                inboxInitialized[connectionId] = true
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
