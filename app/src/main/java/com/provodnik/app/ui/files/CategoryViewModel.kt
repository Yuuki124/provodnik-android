package com.provodnik.app.ui.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provodnik.app.AppContainer
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PropertiesState
import com.provodnik.app.data.SortKey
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
import java.io.FileInputStream

data class CategoryUiState(
    val category: CategoryType,
    val entries: List<LocalEntry> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val selectionMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val sort: SortKey = SortKey.NAME,
    val ascending: Boolean = true,
    val grid: Boolean = false,
) {
    val visibleEntries: List<LocalEntry>
        get() = sortFileItems(entries, sort, ascending)
}

class CategoryViewModel(
    private val container: AppContainer,
    val category: CategoryType,
) : ViewModel() {
    private val repo = container.repo
    private val transfers = container.transfers
    private val messenger = container.messenger
    private val clipboard = container.clipboard

    private val _state = MutableStateFlow(
        CategoryUiState(
            category = category,
            sort = if (category == CategoryType.RECENT) SortKey.DATE else SortKey.NAME,
            ascending = category != CategoryType.RECENT,
        ),
    )
    val state: StateFlow<CategoryUiState> = _state.asStateFlow()

    private val _properties = MutableStateFlow<PropertiesState?>(null)
    val properties: StateFlow<PropertiesState?> = _properties.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repo.category(category) } }
            result.fold(
                onSuccess = { list ->
                    _state.update { it.copy(entries = list, loading = false, error = null) }
                },
                onFailure = {
                    _state.update {
                        it.copy(
                            loading = false,
                            entries = emptyList(),
                            error = "Не удалось прочитать файлы. Разрешите Проводнику доступ ко всем файлам.",
                        )
                    }
                },
            )
        }
    }

    fun toggleSelect(path: String) {
        _state.update { s ->
            if (!s.selectionMode) {
                s.copy(selectionMode = true, selected = setOf(path))
            } else {
                val next = if (path in s.selected) s.selected - path else s.selected + path
                if (next.isEmpty()) s.copy(selectionMode = false, selected = emptySet())
                else s.copy(selected = next)
            }
        }
    }

    fun selectAll() {
        _state.update { s ->
            val all = s.visibleEntries.map { it.path }.toSet()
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

    fun toggleGrid() {
        _state.update { it.copy(grid = !it.grid) }
    }

    fun copyToClipboard(paths: List<String>) {
        clipboard.copy(paths)
        exitSelection()
        messenger.show("Скопировано: ${paths.size}. Откройте папку в «Файлах» и нажмите «Вставить»")
    }

    fun deletePaths(paths: List<String>) {
        if (paths.isEmpty()) return
        exitSelection()
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (paths.size == 1) "Удаление: ${File(paths[0]).name}" else "Удаление объектов: ${paths.size}",
            )
            val error = withContext(Dispatchers.IO) {
                var failed = 0
                var lastError: String? = null
                for (path in paths) {
                    val file = File(path)
                    transfers.detail(taskId, "Удаление: ${file.name}")
                    if (!repo.deleteRecursive(file)) {
                        failed++
                        lastError = "Не удалось удалить «${file.name}»"
                    }
                }
                if (failed == 0) null else (lastError ?: "Не удалось удалить объектов: $failed")
            }
            transfers.finish(taskId, error)
            if (error != null) messenger.show(error) else messenger.show("Удалено: ${paths.size}")
            refresh()
        }
    }

    fun showProperties(path: String) {
        val file = File(path)
        _properties.value = PropertiesState(title = file.name, loading = true)
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { repo.properties(file) }
            _properties.value = PropertiesState(title = file.name, rows = rows, loading = false)
        }
    }

    fun dismissProperties() {
        _properties.value = null
    }

    fun sendToPc(paths: List<String>, connection: PcConnection) {
        exitSelection()
        val files = paths.map { File(it) }.filter { it.isFile && it.exists() }
        if (files.isEmpty()) {
            messenger.show("Выберите файлы для отправки")
            return
        }
        viewModelScope.launch {
            val taskId = transfers.start("Отправка на ПК «${connection.name}»", "Подключение…")
            try {
                val info = withContext(Dispatchers.IO) {
                    PcLinkClient.hello(connection, container.store.deviceId, container.store.deviceName)
                }
                var sent = 0
                var failed = 0
                var lastError: String? = null
                for (file in files) {
                    transfers.detail(taskId, "Отправка: ${file.name}")
                    try {
                        withContext(Dispatchers.IO) {
                            FileInputStream(file).use { input ->
                                PcLinkClient.upload(connection, info.receiveDir, file.name, input, file.length()) { done, total ->
                                    transfers.progress(taskId, done, total, "Отправка: ${file.name}")
                                }
                            }
                        }
                        sent++
                    } catch (e: PcLinkException) {
                        failed++
                        lastError = e.message
                    } catch (e: Throwable) {
                        failed++
                        lastError = e.message ?: "Ошибка отправки"
                    }
                }
                if (failed == 0) {
                    transfers.finish(taskId)
                    messenger.show("Отправлено на ПК: $sent")
                } else {
                    transfers.finish(taskId, "Отправлено: $sent, ошибок: $failed. ${lastError ?: ""}".trim())
                    messenger.show("Не все файлы отправлены: $failed")
                }
            } catch (e: Throwable) {
                val message = (e as? PcLinkException)?.message ?: e.message ?: "Нет связи с компьютером"
                transfers.finish(taskId, message)
                messenger.show("Не удалось отправить на ПК: $message")
            }
        }
    }
}
