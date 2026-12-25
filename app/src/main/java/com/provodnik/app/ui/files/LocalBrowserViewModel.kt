package com.provodnik.app.ui.files

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provodnik.app.AppContainer
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.PropertiesState
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.joinLocalPath
import com.provodnik.app.data.sortFileItems
import com.provodnik.app.data.uniqueNameIn
import com.provodnik.app.data.validateFileName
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

data class LocalUiState(
    val currentPath: String,
    val rootPath: String,
    val storageLabel: String,
    val entries: List<LocalEntry> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val selectionMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val searchActive: Boolean = false,
    val query: String = "",
    val sort: SortKey = SortKey.NAME,
    val ascending: Boolean = true,
    val grid: Boolean = false,
    val showHidden: Boolean = false,
) {
    val visibleEntries: List<LocalEntry>
        get() {
            val q = query.trim()
            val filtered = if (q.isEmpty()) entries else entries.filter { it.name.contains(q, ignoreCase = true) }
            return sortFileItems(filtered, sort, ascending)
        }

    val currentDirName: String
        get() = currentPath.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }

    /** Хлебные крошки от корня хранилища до текущей папки. */
    val breadcrumbs: List<Pair<String, String>>
        get() {
            val root = rootPath.trimEnd('/').ifEmpty { "/" }
            val result = ArrayList<Pair<String, String>>()
            result += storageLabel to root.ifEmpty { "/" }
            val current = currentPath.trimEnd('/').ifEmpty { "/" }
            if (current != root && current.startsWith(root)) {
                val relative = current.removePrefix(root).trim('/')
                var acc = root
                if (relative.isNotEmpty()) {
                    for (segment in relative.split('/')) {
                        if (segment.isEmpty()) continue
                        acc = if (acc == "/") "/$segment" else "$acc/$segment"
                        result += segment to acc
                    }
                }
            }
            return result
        }
}

class LocalBrowserViewModel(
    private val container: AppContainer,
    initialPath: String,
) : ViewModel() {

    private val repo = container.repo
    private val store = container.store
    private val transfers = container.transfers
    private val messenger = container.messenger
    private val clipboard = container.clipboard

    private val initialAbs: String = File(
        initialPath.ifBlank { Environment.getExternalStorageDirectory().absolutePath },
    ).absolutePath.trimEnd('/').ifEmpty { "/" }

    private val storageRoots = repo.storageRoots()
    private val matchedRoot = storageRoots
        .filter { root -> initialAbs == root.path || initialAbs.startsWith(root.path.trimEnd('/') + "/") }
        .maxByOrNull { it.path.length }
    private val rootPath: String = matchedRoot?.path ?: when {
        initialAbs.startsWith("/storage/") -> "/storage"
        else -> "/"
    }
    private val storageLabel: String = matchedRoot?.label ?: when (rootPath) {
        "/storage" -> "Хранилище"
        "/" -> "Корень"
        else -> File(rootPath).name.ifBlank { "Хранилище" }
    }

    private val _state = MutableStateFlow(
        LocalUiState(
            currentPath = initialAbs,
            rootPath = rootPath,
            storageLabel = storageLabel,
            loading = true,
            sort = store.localSort,
            ascending = store.localSortAsc,
            grid = store.localGrid,
            showHidden = store.showHidden,
        ),
    )
    val state: StateFlow<LocalUiState> = _state.asStateFlow()

    private val _properties = MutableStateFlow<PropertiesState?>(null)
    val properties: StateFlow<PropertiesState?> = _properties.asStateFlow()

    init {
        loadEntries(initialAbs)
    }

    private fun loadEntries(path: String) {
        viewModelScope.launch {
            val showHidden = _state.value.showHidden
            val entries = withContext(Dispatchers.IO) {
                val dir = File(path)
                if (!dir.exists() || !dir.isDirectory) return@withContext null
                runCatching { repo.listDirectory(dir, showHidden) }.getOrNull()
            }
            if (_state.value.currentPath != path) return@launch
            if (entries == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        entries = emptyList(),
                        error = "Не удалось открыть папку. Проверьте, что папка существует и разрешён доступ к файлам.",
                    )
                }
            } else {
                _state.update { it.copy(loading = false, entries = entries, error = null) }
            }
        }
    }

    fun openPath(path: String) {
        if (path == _state.value.currentPath) return
        _state.update {
            it.copy(
                currentPath = path,
                loading = true,
                error = null,
                entries = emptyList(),
                selectionMode = false,
                selected = emptySet(),
                searchActive = false,
                query = "",
            )
        }
        loadEntries(path)
    }

    fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        loadEntries(_state.value.currentPath)
    }

    /** Возвращает true, если событие «Назад» обработано внутри проводника. */
    fun handleBack(): Boolean {
        val s = _state.value
        if (s.selectionMode) {
            exitSelection()
            return true
        }
        if (s.searchActive || s.query.isNotEmpty()) {
            closeSearch()
            return true
        }
        val current = s.currentPath.trimEnd('/').ifEmpty { "/" }
        val root = s.rootPath.trimEnd('/').ifEmpty { "/" }
        if (current != root && current.startsWith(root)) {
            val parent = File(current).parent ?: return false
            val parentPath = if (parent.length < root.length) root else parent
            openPath(parentPath)
            return true
        }
        return false
    }

    // ---------- Выделение и фильтр ----------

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

    fun exitSelection() {
        _state.update { it.copy(selectionMode = false, selected = emptySet()) }
    }

    fun selectAll() {
        _state.update { s ->
            val all = s.visibleEntries.map { it.path }.toSet()
            s.copy(selectionMode = all.isNotEmpty(), selected = all)
        }
    }

    fun toggleSearch() {
        _state.update { it.copy(searchActive = !it.searchActive, query = "") }
    }

    fun closeSearch() {
        _state.update { it.copy(searchActive = false, query = "") }
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
    }

    // ---------- Сортировка и вид ----------

    fun setSort(key: SortKey) {
        store.localSort = key
        _state.update { it.copy(sort = key) }
    }

    fun toggleSortDirection() {
        val next = !_state.value.ascending
        store.localSortAsc = next
        _state.update { it.copy(ascending = next) }
    }

    fun toggleGrid() {
        val next = !_state.value.grid
        store.localGrid = next
        _state.update { it.copy(grid = next) }
    }

    fun toggleHidden() {
        val next = !_state.value.showHidden
        store.showHidden = next
        _state.update { it.copy(showHidden = next) }
        refresh()
    }

    // ---------- Операции ----------

    fun createFolder(rawName: String) {
        val name = rawName.trim()
        if (validateFileName(name) != null) return
        viewModelScope.launch {
            val dir = File(_state.value.currentPath)
            val error = withContext(Dispatchers.IO) {
                val target = File(dir, name)
                when {
                    target.exists() -> "Папка «$name» уже существует"
                    !target.mkdirs() -> "Не удалось создать папку «$name»"
                    else -> null
                }
            }
            if (error != null) messenger.show(error) else {
                messenger.show("Папка создана: $name")
                refresh()
            }
        }
    }

    fun createTextFile(rawName: String) {
        var name = rawName.trim()
        if (validateFileName(name) != null) return
        if (!name.contains('.')) name += ".txt"
        viewModelScope.launch {
            val dir = File(_state.value.currentPath)
            val error = withContext(Dispatchers.IO) {
                val target = File(dir, name)
                when {
                    target.exists() -> "Файл «$name» уже существует"
                    else -> try {
                        if (target.createNewFile()) null else "Не удалось создать файл «$name»"
                    } catch (e: Throwable) {
                        e.message ?: "Не удалось создать файл «$name»"
                    }
                }
            }
            if (error != null) messenger.show(error) else {
                messenger.show("Файл создан: $name")
                refresh()
            }
        }
    }

    fun rename(path: String, rawName: String) {
        val newName = rawName.trim()
        if (validateFileName(newName) != null) return
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) {
                val src = File(path)
                if (!src.exists()) return@withContext "Файл не найден"
                if (src.name == newName) return@withContext null
                val target = File(src.parentFile, newName)
                when {
                    target.exists() -> "Объект с именем «$newName» уже существует"
                    src.renameTo(target) -> null
                    else -> "Не удалось переименовать"
                }
            }
            if (error != null) messenger.show(error) else {
                messenger.show("Переименовано в «$newName»")
                refresh()
            }
        }
    }

    fun deletePaths(paths: List<String>) {
        if (paths.isEmpty()) return
        exitSelection()
        viewModelScope.launch {
            val taskId = transfers.start(
                title = if (paths.size == 1) "Удаление: ${File(paths[0]).name}" else "Удаление объектов: ${paths.size}",
                detail = "",
                progress = null,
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
            if (error != null) {
                messenger.show(error)
            } else {
                messenger.show("Удалено: ${paths.size}")
            }
            refresh()
        }
    }

    fun copyToClipboard(paths: List<String>) {
        clipboard.copy(paths)
        exitSelection()
        messenger.show("Скопировано: ${paths.size}. Откройте папку и нажмите «Вставить»")
    }

    fun cutToClipboard(paths: List<String>) {
        clipboard.cut(paths)
        exitSelection()
        messenger.show("Вырезано: ${paths.size}. Откройте папку и нажмите «Вставить»")
    }

    fun paste() {
        val data = clipboard.state.value ?: return
        if (data.paths.isEmpty()) return
        val destDir = File(_state.value.currentPath)
        viewModelScope.launch {
            val sources = data.paths.map { File(it) }.filter { it.exists() }
            if (sources.isEmpty()) {
                clipboard.clear()
                messenger.show("Исходные файлы больше не существуют")
                return@launch
            }
            if (data.cut && sources.all { it.parentFile?.absolutePath == destDir.absolutePath }) {
                clipboard.clear()
                messenger.show("Объекты уже находятся в этой папке")
                return@launch
            }
            val taskId = transfers.start(
                title = if (data.cut) "Перемещение: ${sources.size}" else "Копирование: ${sources.size}",
                detail = "Подсчёт размера…",
            )
            val result = withContext(Dispatchers.IO) {
                val totalBytes = sources.sumOf { repo.sizeOf(it) }.coerceAtLeast(1L)
                var copiedBytes = 0L
                var processed = 0
                var failed = 0
                var lastError: String? = null
                for (source in sources) {
                    if (data.cut && source.parentFile?.absolutePath == destDir.absolutePath) continue
                    try {
                        val onBytes: (Int) -> Unit = { chunk ->
                            copiedBytes += chunk
                            transfers.progress(taskId, copiedBytes, totalBytes)
                        }
                        val onFile: (String) -> Unit = { name ->
                            transfers.detail(taskId, "Файл: $name")
                        }
                        if (data.cut) repo.moveRecursive(source, destDir, onBytes, onFile)
                        else repo.copyRecursive(source, destDir, onBytes, onFile)
                        processed++
                    } catch (e: Throwable) {
                        failed++
                        lastError = e.message ?: "Ошибка при обработке «${source.name}»"
                    }
                }
                Triple(failed, lastError, processed)
            }
            val (failed, lastError, count) = result
            if (failed == 0) {
                transfers.finish(taskId)
                if (data.cut) clipboard.clear()
                messenger.show(if (data.cut) "Перемещено: $count" else "Скопировано: $count")
            } else {
                transfers.finish(taskId, "Ошибок: $failed. ${lastError ?: ""}".trim())
                messenger.show("Не все объекты обработаны. $lastError")
            }
            refresh()
        }
    }

    fun zip(paths: List<String>) {
        if (paths.isEmpty()) return
        exitSelection()
        val dir = File(_state.value.currentPath)
        val sources = paths.map { File(it) }.filter { it.exists() }
        if (sources.isEmpty()) return
        val desired = if (sources.size == 1) {
            val one = sources.first()
            if (one.isDirectory) "${one.name}.zip" else "${one.nameWithoutExtension}.zip"
        } else {
            "Архив.zip"
        }
        viewModelScope.launch {
            val zipFile = withContext(Dispatchers.IO) { File(dir, uniqueNameIn(dir, desired)) }
            val taskId = transfers.start("Сжатие в ZIP: ${zipFile.name}", "Подготовка…")
            val error = withContext(Dispatchers.IO) {
                try {
                    repo.zipFiles(sources, zipFile) { name ->
                        transfers.detail(taskId, "Файл: $name")
                    }
                    null
                } catch (e: Throwable) {
                    e.message ?: "Не удалось создать архив"
                }
            }
            transfers.finish(taskId, error)
            if (error != null) messenger.show("Ошибка архивации: $error")
            else messenger.show("Создан архив: ${zipFile.name}")
            refresh()
        }
    }

    fun unzip(path: String) {
        exitSelection()
        val dir = File(_state.value.currentPath)
        val zipFile = File(path)
        if (!zipFile.exists()) return
        viewModelScope.launch {
            val taskId = transfers.start("Распаковка: ${zipFile.name}", "Подготовка…")
            var created: File? = null
            val error = withContext(Dispatchers.IO) {
                try {
                    created = repo.unzip(zipFile, dir) { name ->
                        transfers.detail(taskId, "Файл: $name")
                    }
                    null
                } catch (e: Throwable) {
                    e.message ?: "Не удалось распаковать архив"
                }
            }
            transfers.finish(taskId, error)
            if (error != null) messenger.show("Ошибка распаковки: $error")
            else messenger.show("Распаковано в папку: ${created?.name ?: ""}")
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

    fun sendToPc(paths: List<String>, connection: com.provodnik.app.data.PcConnection) {
        exitSelection()
        val files = paths.map { File(it) }.filter { it.isFile && it.exists() }
        if (files.isEmpty()) {
            messenger.show("На ПК можно отправить только файлы (папки сначала сожмите в ZIP)")
            return
        }
        viewModelScope.launch {
            val taskId = transfers.start("Отправка на ПК «${connection.name}»", "Подключение…")
            try {
                val info = withContext(Dispatchers.IO) {
                    PcLinkClient.hello(connection, store.deviceId, store.deviceName)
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
                    val detail = "Отправлено: $sent, ошибок: $failed. ${lastError ?: ""}".trim()
                    transfers.finish(taskId, detail)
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
