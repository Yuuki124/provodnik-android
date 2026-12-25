package com.provodnik.app.ui.network

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provodnik.app.AppContainer
import com.provodnik.app.data.DownloadsSaver
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.PropertiesState
import com.provodnik.app.data.SmbConnection
import com.provodnik.app.data.SmbEntry
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.documentName
import com.provodnik.app.data.documentSize
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.formatDate
import com.provodnik.app.data.mimeTypeFor
import com.provodnik.app.data.sanitizeDownloadName
import com.provodnik.app.data.sortFileItems
import com.provodnik.app.data.validateFileName
import com.provodnik.app.network.SmbConnectionException
import com.provodnik.app.network.SmbSession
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

data class SmbUiState(
    val connection: SmbConnection,
    val currentPath: String = "",
    val entries: List<SmbEntry> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val connected: Boolean = false,
    val selectionMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val sort: SortKey = SortKey.NAME,
    val ascending: Boolean = true,
) {
    val visibleEntries: List<SmbEntry>
        get() = sortFileItems(entries, sort, ascending)

    val breadcrumbs: List<Pair<String, String>>
        get() {
            val result = ArrayList<Pair<String, String>>()
            result += connection.label to ""
            if (currentPath.isNotEmpty()) {
                var accumulated = ""
                for (segment in currentPath.split('/')) {
                    if (segment.isEmpty()) continue
                    accumulated = if (accumulated.isEmpty()) segment else "$accumulated/$segment"
                    result += segment to accumulated
                }
            }
            return result
        }
}

class SmbBrowserViewModel(
    private val container: AppContainer,
    connection: SmbConnection,
) : ViewModel() {
    private val session = SmbSession(connection)
    private val transfers = container.transfers
    private val messenger = container.messenger
    private val context = container.appContext

    private val _state = MutableStateFlow(SmbUiState(connection = connection))
    val state: StateFlow<SmbUiState> = _state.asStateFlow()

    private val _properties = MutableStateFlow<PropertiesState?>(null)
    val properties: StateFlow<PropertiesState?> = _properties.asStateFlow()

    init {
        load("")
    }

    private fun load(path: String) {
        _state.update {
            it.copy(
                currentPath = path,
                loading = true,
                error = null,
                entries = emptyList(),
                selectionMode = false,
                selected = emptySet(),
            )
        }
        viewModelScope.launch {
            try {
                val entries = session.list(path)
                if (_state.value.currentPath == path) {
                    _state.update { it.copy(entries = entries, loading = false, error = null, connected = true) }
                }
            } catch (error: Throwable) {
                if (_state.value.currentPath == path) {
                    _state.update {
                        it.copy(
                            entries = emptyList(),
                            loading = false,
                            error = smbMessage(error),
                            connected = false,
                        )
                    }
                }
            }
        }
    }

    fun openPath(path: String) {
        if (path != _state.value.currentPath) load(path)
    }

    fun refresh() {
        load(_state.value.currentPath)
    }

    fun handleBack(): Boolean {
        val s = _state.value
        if (s.selectionMode) {
            exitSelection()
            return true
        }
        if (s.currentPath.isNotEmpty()) {
            val parent = s.currentPath.substringBeforeLast('/', "")
            openPath(parent)
            return true
        }
        return false
    }

    fun toggleSelect(relPath: String) {
        _state.update { s ->
            if (!s.selectionMode) {
                s.copy(selectionMode = true, selected = setOf(relPath))
            } else {
                val next = if (relPath in s.selected) s.selected - relPath else s.selected + relPath
                if (next.isEmpty()) s.copy(selectionMode = false, selected = emptySet())
                else s.copy(selected = next)
            }
        }
    }

    fun selectAll() {
        _state.update { s ->
            val all = s.visibleEntries.map { it.relPath }.toSet()
            s.copy(selectionMode = all.isNotEmpty(), selected = all)
        }
    }

    fun exitSelection() {
        _state.update { it.copy(selectionMode = false, selected = emptySet()) }
    }

    fun setSort(key: SortKey) {
        _state.update { it.copy(sort = key) }
    }

    fun toggleSortDirection() {
        _state.update { it.copy(ascending = !it.ascending) }
    }

    fun showProperties(entry: SmbEntry) {
        val rows = listOfNotNull(
            "Имя" to entry.name,
            "Путь" to session.urlFor(entry.relPath),
            "Тип" to (if (entry.isDir) "Папка" else entry.kind.label),
            "Размер" to (if (entry.isDir) "—" else formatBytes(entry.size)),
            "Изменён" to formatDate(entry.lastModified),
            "Сервер" to _state.value.connection.location,
        )
        _properties.value = PropertiesState(title = entry.name, rows = rows, loading = false)
    }

    fun dismissProperties() {
        _properties.value = null
    }

    fun mkdir(name: String) {
        if (validateFileName(name) != null) return
        val dir = _state.value.currentPath
        viewModelScope.launch {
            try {
                session.mkdir(dir, name)
                messenger.show("Папка создана: $name")
                refresh()
            } catch (error: Throwable) {
                messenger.show(smbMessage(error))
            }
        }
    }

    fun rename(entry: SmbEntry, newName: String) {
        if (validateFileName(newName) != null) return
        viewModelScope.launch {
            try {
                session.rename(entry.relPath, newName)
                messenger.show("Переименовано в «$newName»")
                refresh()
            } catch (error: Throwable) {
                messenger.show(smbMessage(error))
            }
        }
    }

    fun deleteEntries(entries: List<SmbEntry>) {
        if (entries.isEmpty()) return
        exitSelection()
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (entries.size == 1) "Удаление: ${entries[0].name}" else "Удаление объектов: ${entries.size}",
            )
            var failed = 0
            var lastError: String? = null
            for (entry in entries) {
                transfers.detail(taskId, "Удаление: ${entry.name}")
                try {
                    session.delete(entry.relPath)
                } catch (error: Throwable) {
                    failed++
                    lastError = smbMessage(error)
                }
            }
            if (failed == 0) {
                transfers.finish(taskId)
                messenger.show("Удалено: ${entries.size}")
            } else {
                transfers.finish(taskId, "Ошибок: $failed. ${lastError ?: ""}".trim())
                messenger.show("Не всё удалось удалить. $lastError")
            }
            refresh()
        }
    }

    fun download(entry: SmbEntry) {
        if (entry.isDir) return
        viewModelScope.launch {
            val taskId = transfers.start("Скачивание: ${entry.name}", "Подключение…")
            try {
                val saved = withContext(Dispatchers.IO) {
                    DownloadsSaver.save(context, entry.name, mimeTypeFor(entry.name)) { out ->
                        session.downloadBlocking(entry.relPath, out) { done, total ->
                            transfers.progress(taskId, done, total)
                        }
                    }
                }
                transfers.finish(taskId)
                messenger.show("Сохранено: ${saved.displayPath}")
            } catch (error: Throwable) {
                val message = smbMessage(error)
                transfers.finish(taskId, message)
                messenger.show("Не удалось скачать: $message")
            }
        }
    }

    fun openEntry(entry: SmbEntry) {
        if (entry.isDir) {
            openPath(entry.relPath)
            return
        }
        viewModelScope.launch {
            val taskId = transfers.start("Открытие: ${entry.name}", "Загрузка…")
            try {
                val cacheDir = File(context.cacheDir, "smb_open").apply { mkdirs() }
                val file = File(cacheDir, sanitizeDownloadName(entry.name))
                withContext(Dispatchers.IO) {
                    FileOutputStream(file).use { out ->
                        session.downloadBlocking(entry.relPath, out) { done, total ->
                            transfers.progress(taskId, done, total)
                        }
                    }
                }
                transfers.finish(taskId)
                if (!FileActions.openFile(context, file)) {
                    messenger.show("Файл загружен, но нет приложения для его открытия")
                }
            } catch (error: Throwable) {
                val message = smbMessage(error)
                transfers.finish(taskId, message)
                messenger.show("Не удалось открыть файл: $message")
            }
        }
    }

    fun uploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val dir = _state.value.currentPath
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (uris.size == 1) "Загрузка: ${documentName(context, uris[0])}" else "Загрузка файлов: ${uris.size}",
                detail = "Подготовка…",
            )
            var uploaded = 0
            var failed = 0
            var lastError: String? = null
            for (uri in uris) {
                val name = documentName(context, uri)
                val size = documentSize(context, uri)
                transfers.detail(taskId, "Загрузка: $name")
                try {
                    val input = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri) }
                        ?: throw IOException("Не удалось открыть файл")
                    input.use { stream ->
                        session.upload(dir, name, stream, size) { done, total ->
                            transfers.progress(taskId, done, total, "Загрузка: $name")
                        }
                    }
                    uploaded++
                } catch (error: Throwable) {
                    failed++
                    lastError = smbMessage(error)
                }
            }
            if (failed == 0) {
                transfers.finish(taskId)
                messenger.show("Загружено в сетевую папку: $uploaded")
            } else {
                transfers.finish(taskId, "Загружено: $uploaded, ошибок: $failed. ${lastError ?: ""}".trim())
                messenger.show("Не все файлы загружены: $failed")
            }
            refresh()
        }
    }

    private fun smbMessage(error: Throwable): String =
        (error as? SmbConnectionException)?.message ?: error.message ?: "Ошибка сетевой папки"

    override fun onCleared() {
        session.close()
        super.onCleared()
    }
}
