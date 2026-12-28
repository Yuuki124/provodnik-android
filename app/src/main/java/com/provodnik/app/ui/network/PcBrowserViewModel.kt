package com.provodnik.app.ui.network

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provodnik.app.AppContainer
import com.provodnik.app.data.DownloadsSaver
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PcInboxItem
import com.provodnik.app.data.PcInfo
import com.provodnik.app.data.PendingUpload
import com.provodnik.app.data.PropertiesState
import com.provodnik.app.data.RemoteEntry
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.documentName
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.mimeTypeFor
import com.provodnik.app.data.sanitizeDownloadName
import com.provodnik.app.data.sortFileItems
import com.provodnik.app.network.PcLinkClient
import com.provodnik.app.network.PcLinkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class PcBrowserState(
    val currentPath: String = "",
    val info: PcInfo? = null,
    val entries: List<RemoteEntry> = emptyList(),
    val parent: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val initialized: Boolean = false,
) {
    val visibleEntries: List<RemoteEntry>
        get() = sortFileItems(entries, SortKey.NAME, true)
}

class PcBrowserViewModel(
    private val container: AppContainer,
    private val connection: PcConnection,
) : ViewModel() {
    private val service = container.pcService
    private val store = container.store
    private val transfers = container.transfers
    private val messenger = container.messenger
    private val context = container.appContext

    private val _state = MutableStateFlow(PcBrowserState())
    val state: StateFlow<PcBrowserState> = _state.asStateFlow()

    private val _properties = MutableStateFlow<PropertiesState?>(null)
    val properties: StateFlow<PropertiesState?> = _properties.asStateFlow()

    init {
        viewModelScope.launch {
            service.runtimes.collect { map ->
                val runtime = map[connection.id] ?: return@collect
                val info = runtime.info
                if (info != null) {
                    _state.update { it.copy(info = info) }
                    if (!_state.value.initialized) {
                        _state.update { it.copy(initialized = true) }
                        val start = info.receiveDir.ifBlank { info.roots.firstOrNull()?.path.orEmpty() }
                        if (start.isNotBlank()) loadInternal(start)
                    }
                }
            }
        }
        viewModelScope.launch {
            val initial = store.pcConnection(connection.id) ?: connection
            var previousIds = container.uploads.itemsFor(initial).map { it.id }.toSet()
            container.uploads.pending.collect { list ->
                val live = store.pcConnection(connection.id) ?: connection
                val currentIds = list.filter { container.uploads.belongsTo(it, live) }.map { it.id }.toSet()
                if (previousIds.any { it !in currentIds } && service.runtimes.value[connection.id]?.online == true) {
                    refresh()
                }
                previousIds = currentIds
            }
        }
    }

    private fun loadInternal(path: String, clearEntries: Boolean = true) {
        _state.update {
            it.copy(
                currentPath = path,
                loading = true,
                error = null,
                entries = if (clearEntries) emptyList() else it.entries,
                parent = if (clearEntries) null else it.parent,
            )
        }
        viewModelScope.launch {
            try {
                val list = PcLinkClient.list(connection, path)
                if (_state.value.currentPath == path) {
                    _state.update {
                        it.copy(
                            currentPath = list.path,
                            parent = list.parent,
                            entries = list.entries,
                            loading = false,
                            error = null,
                        )
                    }
                }
            } catch (error: Throwable) {
                if (_state.value.currentPath == path) {
                    val message = (error as? PcLinkException)?.message
                        ?: error.message
                        ?: "Не удалось прочитать папку на компьютере"
                    _state.update { it.copy(loading = false, error = message) }
                }
            }
        }
    }

    fun load(path: String) {
        if (path.isNotBlank()) loadInternal(path)
    }

    fun refresh() {
        val path = _state.value.currentPath.ifBlank { _state.value.info?.receiveDir.orEmpty() }
        if (path.isNotBlank()) loadInternal(path, clearEntries = false)
    }

    fun goUp(): Boolean {
        val parent = _state.value.parent ?: return false
        loadInternal(parent)
        return true
    }

    fun showProperties(entry: RemoteEntry) {
        val rows = listOf(
            "Имя" to entry.name,
            "Путь на ПК" to entry.path,
            "Тип" to (if (entry.isDir) "Папка" else entry.kind.label),
            "Размер" to (if (entry.isDir) "—" else formatBytes(entry.size)),
            "Компьютер" to connection.name,
        )
        _properties.value = PropertiesState(entry.name, rows, loading = false)
    }

    fun dismissProperties() {
        _properties.value = null
    }

    fun downloadFile(entry: RemoteEntry) {
        if (entry.isDir) return
        viewModelScope.launch {
            val taskId = transfers.start("Скачивание: ${entry.name}", "Подключение…")
            try {
                val saved = withContext(Dispatchers.IO) {
                    DownloadsSaver.save(context, entry.name, mimeTypeFor(entry.name)) { out ->
                        PcLinkClient.downloadBlocking(connection, entry.path, out) { done, total ->
                            transfers.progress(taskId, done, total)
                        }
                    }
                }
                transfers.finish(taskId)
                messenger.show("Сохранено: ${saved.displayPath}")
            } catch (error: Throwable) {
                val message = (error as? PcLinkException)?.message ?: error.message ?: "Ошибка скачивания"
                transfers.finish(taskId, message)
                messenger.show("Не удалось скачать: $message")
            }
        }
    }

    fun openFile(entry: RemoteEntry) {
        if (entry.isDir) {
            load(entry.path)
            return
        }
        viewModelScope.launch {
            val taskId = transfers.start("Открытие: ${entry.name}", "Загрузка с ПК…")
            try {
                val cacheDir = File(context.cacheDir, "pc_open").apply { mkdirs() }
                val file = File(cacheDir, sanitizeDownloadName(entry.name))
                withContext(Dispatchers.IO) {
                    FileOutputStream(file).use { out ->
                        PcLinkClient.downloadBlocking(connection, entry.path, out) { done, total ->
                            transfers.progress(taskId, done, total)
                        }
                    }
                }
                transfers.finish(taskId)
                if (!FileActions.openFile(context, file)) {
                    messenger.show("Файл загружен, но нет приложения для его открытия")
                }
            } catch (error: Throwable) {
                val linkError = error as? PcLinkException
                val message = when {
                    linkError?.status == 404 -> "Файл больше недоступен на компьютере"
                    linkError?.message != null -> linkError.message
                    error.message != null -> error.message
                    else -> "Ошибка скачивания"
                }
                transfers.finish(taskId, message)
                messenger.show("Не удалось открыть файл: $message")
            }
        }
    }

    fun downloadInbox(item: PcInboxItem) {
        downloadInboxInternal(listOf(item))
    }

    fun downloadAllInbox(items: List<PcInboxItem>) {
        downloadInboxInternal(items)
    }

    private fun downloadInboxInternal(items: List<PcInboxItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (items.size == 1) "Скачивание с ПК: ${items[0].name}" else "Скачивание входящих: ${items.size}",
                detail = "Подключение…",
            )
            var downloaded = 0
            var failed = 0
            var lastError: String? = null
            for (item in items) {
                transfers.detail(taskId, "Скачивание: ${item.name}")
                try {
                    val saved = withContext(Dispatchers.IO) {
                        DownloadsSaver.save(context, item.name, mimeTypeFor(item.name)) { out ->
                            PcLinkClient.downloadOutboxBlocking(connection, store.deviceId, item.id, out) { done, total ->
                                transfers.progress(taskId, done, total, "Скачивание: ${item.name}")
                            }
                        }
                    }
                    service.markInboxItemDownloaded(connection.id, item.id)
                    downloaded++
                    lastError = null
                    if (items.size == 1) messenger.show("Сохранено: ${saved.displayPath}")
                } catch (error: Throwable) {
                    failed++
                    lastError = (error as? PcLinkException)?.message ?: error.message ?: "Ошибка скачивания"
                }
            }
            if (failed == 0) {
                transfers.finish(taskId)
                if (items.size > 1) messenger.show("Скачано файлов: $downloaded в «Загрузки/Provodnik»")
            } else {
                transfers.finish(taskId, "Скачано: $downloaded, ошибок: $failed. ${lastError ?: ""}".trim())
                messenger.show("Не все файлы скачаны: $failed")
            }
        }
    }

    fun uploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val dir = _state.value.currentPath.ifBlank { _state.value.info?.receiveDir.orEmpty() }
        val live = store.pcConnection(connection.id) ?: connection
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (uris.size == 1) "Подготовка к отправке на ПК: ${documentName(context, uris[0])}" else "Подготовка файлов к отправке: ${uris.size}",
                detail = "Подготовка…",
            )
            var queued = 0
            var failed = 0
            var lastError: String? = null
            for (uri in uris) {
                val name = documentName(context, uri)
                transfers.detail(taskId, "Подготовка: $name")
                try {
                    withContext(Dispatchers.IO) {
                        container.uploads.enqueueFromUri(connection.id, live.pcId, dir, uri, name) { done, total ->
                            transfers.progress(taskId, done, total, "Подготовка: $name")
                        }
                    }
                    queued++
                } catch (error: Throwable) {
                    failed++
                    lastError = error.message ?: "Не удалось прочитать файл"
                }
            }
            if (failed == 0) {
                transfers.finish(taskId)
            } else {
                transfers.finish(taskId, "Добавлено: $queued, ошибок: $failed. ${lastError ?: ""}".trim())
                messenger.show("Не все файлы добавлены в очередь: $failed")
            }
            if (queued > 0) {
                val online = service.runtimes.value[connection.id]?.online == true
                messenger.show(
                    if (online) "Файлы добавлены в очередь на отправку: $queued"
                    else "Нет связи с ПК. Файлы сохранены в очередь и отправятся при подключении: $queued",
                )
                if (online) service.kickUploads(connection.id)
            }
        }
    }

    fun retryUpload(item: PendingUpload) {
        container.uploads.clearError(item.id)
        service.kickUploads(connection.id)
    }

    fun cancelUpload(item: PendingUpload) {
        container.uploads.remove(item.id)
    }

    fun renamePhone(rawName: String) {
        val clean = rawName.trim()
        if (clean.isEmpty()) return
        store.deviceName = clean
        service.reload()
        messenger.show("Имя телефона сохранено: $clean")
    }

    fun disconnect() {
        service.remove(connection.id)
    }
}
