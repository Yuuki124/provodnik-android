package com.provodnik.app.ui.network

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.provodnik.app.data.PcInboxItem
import com.provodnik.app.data.PendingUpload
import com.provodnik.app.data.fileKind
import com.provodnik.app.data.formatBytes
import com.provodnik.app.ui.components.ConfirmDialog
import com.provodnik.app.ui.components.EmptyState
import com.provodnik.app.ui.components.FileRow
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.MenuAction
import com.provodnik.app.ui.components.PropertiesDialog
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.TextInputDialog
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.entryMeta
import com.provodnik.app.ui.components.simpleViewModelFactory
import java.io.File

@Composable
private fun PcTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RootChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ErrorBanner(text: String, buttonText: String, onButton: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onButton,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
            Text(buttonText)
        }
    }
}

@Composable
private fun PendingUploadsCard(
    items: List<PendingUpload>,
    online: Boolean,
    onRetry: (PendingUpload) -> Unit,
    onRemove: (PendingUpload) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(10.dp),
    ) {
        Text(
            text = "Ожидают отправки на ПК: ${items.size}" + if (online) "" else " · ждём связь",
            style = MaterialTheme.typography.titleSmall,
        )
        for (item in items) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val status = when {
                        item.error != null -> "ошибка: ${item.error}"
                        online -> "отправляется…"
                        else -> "отправится при подключении"
                    }
                    Text(
                        text = "${formatBytes(item.size)} · $status",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.error != null && online) {
                    IconButton(onClick = { onRetry(item) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Повторить")
                    }
                }
                IconButton(onClick = { onRemove(item) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Убрать из очереди")
                }
            }
        }
    }
}

@Composable
private fun PcFilesTab(
    state: PcBrowserState,
    runtimeOnline: Boolean,
    runtimeExists: Boolean,
    vm: PcBrowserViewModel,
    onUploadClick: () -> Unit,
    menuForPath: String?,
    onMenuForPath: (String?) -> Unit,
) {
    val info = state.info
    val visibleEntries = remember(state.entries) { state.visibleEntries }
    Column(Modifier.fillMaxSize()) {
        if (info != null) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    RootChip(
                        text = "Старт",
                        selected = state.currentPath == info.receiveDir,
                        onClick = { vm.load(info.receiveDir) },
                    )
                }
                items(info.roots, key = { it.path + "|" + it.name }) { root ->
                    RootChip(
                        text = root.name,
                        selected = state.currentPath == root.path,
                        onClick = { vm.load(root.path) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.goUp() }, enabled = state.parent != null) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Вверх")
                }
                Text(
                    text = state.currentPath.ifBlank { "…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = vm::refresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onUploadClick,
                enabled = runtimeExists,
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Загрузить файлы на ПК")
            }
            if (runtimeExists && !runtimeOnline) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "файлы встанут в очередь",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                !runtimeExists -> {
                    EmptyState(
                        icon = Icons.Rounded.Computer,
                        title = "Компьютер не подключён",
                        text = "Вернитесь в раздел «Сеть» и подключите компьютер заново.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                info == null && state.loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Подключение к компьютеру…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                state.loading && state.entries.isEmpty() -> {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                state.error != null && state.entries.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EmptyState(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "Не удалось открыть папку",
                            text = state.error ?: "",
                        )
                        Button(onClick = vm::refresh) { Text("Повторить") }
                    }
                }
                visibleEntries.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Папка пуста",
                        text = "Здесь нет файлов. Загрузите файлы с телефона или откройте другую папку на компьютере.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
                    ) {
                        items(visibleEntries, key = { it.path }) { entry ->
                            Box(Modifier.fillMaxWidth()) {
                                FileRow(
                                    name = entry.name,
                                    meta = entryMeta(entry),
                                    kind = entry.kind,
                                    onClick = { if (entry.isDir) vm.load(entry.path) else vm.openFile(entry) },
                                    onMoreClick = { onMenuForPath(entry.path) },
                                )
                                if (menuForPath == entry.path) {
                                    DropdownMenu(expanded = true, onDismissRequest = { onMenuForPath(null) }) {
                                        MenuAction(
                                            "Открыть",
                                            if (entry.isDir) Icons.Rounded.FolderOpen else Icons.Rounded.FileOpen,
                                        ) {
                                            onMenuForPath(null)
                                            if (entry.isDir) vm.load(entry.path) else vm.openFile(entry)
                                        }
                                        if (!entry.isDir) {
                                            MenuAction("Скачать в «Загрузки»", Icons.Rounded.Download) {
                                                onMenuForPath(null)
                                                vm.downloadFile(entry)
                                            }
                                        }
                                        MenuAction("Свойства", Icons.Rounded.Info) {
                                            onMenuForPath(null)
                                            vm.showProperties(entry)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PcInboxTab(
    items: List<PcInboxItem>,
    onDownload: (PcInboxItem) -> Unit,
    onDownloadAll: (List<PcInboxItem>) -> Unit,
    inboxMenuId: Long?,
    onInboxMenuId: (Long?) -> Unit,
) {
    if (items.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Download,
            title = "Нет файлов с ПК",
            text = "На компьютере откройте «Обмен с телефоном» и нажмите «Отправить файлы…» у этого телефона. Файлы появятся здесь автоматически.",
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Файлы, отправленные с компьютера. Нажмите на файл, чтобы скачать его в «Загрузки/Provodnik».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = { onDownloadAll(items) }) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Скачать все (${items.size})")
            }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 24.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth()) {
                    FileRow(
                        name = item.name,
                        meta = formatBytes(item.size) + " · нажмите, чтобы скачать",
                        kind = fileKind(item.name, false),
                        onClick = { onDownload(item) },
                        onMoreClick = { onInboxMenuId(item.id) },
                    )
                    if (inboxMenuId == item.id) {
                        DropdownMenu(expanded = true, onDismissRequest = { onInboxMenuId(null) }) {
                            MenuAction("Скачать в «Загрузки»", Icons.Rounded.Download) {
                                onInboxMenuId(null)
                                onDownload(item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PcBrowserScreen(connectionId: String, onBack: () -> Unit) {
    val container = LocalContainer.current
    val connection = remember(connectionId) { container.store.pcConnection(connectionId) }
    if (connection == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val vm: PcBrowserViewModel = viewModel(
        factory = simpleViewModelFactory { PcBrowserViewModel(container, connection) },
    )
    val state by vm.state.collectAsState()
    val properties by vm.properties.collectAsState()
    val runtimes by container.pcService.runtimes.collectAsState()
    val runtime = runtimes[connectionId]
    val pendingAll by container.uploads.pending.collectAsState()
    val liveConnection = runtime?.connection ?: connection
    val pendingUploads = pendingAll.filter { container.uploads.belongsTo(it, liveConnection) }

    var tabInbox by remember { mutableStateOf(false) }
    var menuForPath by remember { mutableStateOf<String?>(null) }
    var inboxMenuId by remember { mutableStateOf<Long?>(null) }
    var showRenamePhone by remember { mutableStateOf(false) }
    var showDisconnect by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.uploadUris(uris)
    }

    BackHandler {
        if (tabInbox) {
            tabInbox = false
        } else if (!vm.goUp()) {
            onBack()
        }
    }

    val pcTitle = runtime?.pcName ?: connection.name
    val subtitle = when {
        runtime?.authError == true -> "код подключения устарел"
        runtime?.online == true -> "в сети · ${connection.baseUrl}"
        runtime == null || runtime.lastSeen == 0L -> "подключение…"
        else -> "нет связи · ${connection.baseUrl}"
    }

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = pcTitle,
                subtitle = subtitle,
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        vm.refresh()
                        container.pcService.reload()
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                    }
                    Box {
                        IconButton(onClick = { topMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Меню")
                        }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            MenuAction("Имя телефона", Icons.Rounded.Edit) {
                                topMenu = false
                                showRenamePhone = true
                            }
                            MenuAction("Отключить компьютер", Icons.Rounded.Delete, destructive = true) {
                                topMenu = false
                                showDisconnect = true
                            }
                        }
                    }
                    TransfersAction()
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                runtime?.authError == true -> {
                    ErrorBanner(
                        text = "Код подключения больше не действует. На компьютере запущен новый сеанс Проводника — отключите компьютер и подключитесь заново по новому коду или QR-коду.",
                        buttonText = "Отключить",
                        onButton = {
                            vm.disconnect()
                            onBack()
                        },
                    )
                }
                runtime?.online != true -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (runtime == null || runtime.lastSeen == 0L) {
                                "Подключение к компьютеру…"
                            } else {
                                "Нет связи с компьютером. Проверяем подключение…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (pendingUploads.isNotEmpty()) {
                PendingUploadsCard(
                    items = pendingUploads,
                    online = runtime?.online == true,
                    onRetry = vm::retryUpload,
                    onRemove = vm::cancelUpload,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PcTabButton(
                    text = "Файлы ПК",
                    selected = !tabInbox,
                    onClick = { tabInbox = false },
                    modifier = Modifier.weight(1f),
                )
                PcTabButton(
                    text = "Входящие с ПК (${runtime?.inbox?.size ?: 0})",
                    selected = tabInbox,
                    onClick = { tabInbox = true },
                    modifier = Modifier.weight(1f),
                )
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (!tabInbox) {
                    PcFilesTab(
                        state = state,
                        runtimeOnline = runtime?.online == true,
                        runtimeExists = runtime != null,
                        vm = vm,
                        onUploadClick = { uploadLauncher.launch(arrayOf("*/*")) },
                        menuForPath = menuForPath,
                        onMenuForPath = { menuForPath = it },
                    )
                } else {
                    PcInboxTab(
                        items = runtime?.inbox.orEmpty(),
                        onDownload = { vm.downloadInbox(it) },
                        onDownloadAll = { vm.downloadAllInbox(it) },
                        inboxMenuId = inboxMenuId,
                        onInboxMenuId = { inboxMenuId = it },
                    )
                }
            }
        }
    }

    if (showRenamePhone) {
        TextInputDialog(
            title = "Имя телефона",
            label = "Как показывать телефон на ПК",
            initial = container.store.deviceName,
            confirmText = "Сохранить",
            validator = { if (it.trim().isEmpty()) "Введите имя" else null },
            onDismiss = { showRenamePhone = false },
            onConfirm = {
                showRenamePhone = false
                vm.renamePhone(it)
            },
        )
    }
    if (showDisconnect) {
        val disconnectText = buildString {
            append("Связь с «$pcTitle» будет удалена с телефона. На компьютере ничего не изменится.")
            if (pendingUploads.isNotEmpty()) {
                append("\n\nВ очереди на этот ПК файлов: ${pendingUploads.size}. Они сохранятся и отправятся после повторного подключения этого ПК.")
            }
        }
        ConfirmDialog(
            title = "Отключить компьютер?",
            text = disconnectText,
            confirmText = "Отключить",
            onDismiss = { showDisconnect = false },
            onConfirm = {
                showDisconnect = false
                vm.disconnect()
                onBack()
            },
        )
    }
    properties?.let { p ->
        PropertiesDialog(p.title, p.rows.orEmpty(), vm::dismissProperties)
    }
}
