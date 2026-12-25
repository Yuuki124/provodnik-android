package com.provodnik.app.ui.network

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.provodnik.app.data.SmbEntry
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.validateFileName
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

private fun smbSortIcon(key: SortKey): ImageVector = when (key) {
    SortKey.NAME -> Icons.Rounded.Sort
    SortKey.SIZE -> Icons.Rounded.SwapVert
    SortKey.DATE -> Icons.Rounded.AccessTime
    SortKey.TYPE -> Icons.Rounded.Category
}

@Composable
private fun SmbActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
fun SmbBrowserScreen(connectionId: String, onBack: () -> Unit) {
    val container = LocalContainer.current
    val connection = remember(connectionId) {
        container.store.smbConnections().firstOrNull { it.id == connectionId }
    }
    if (connection == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val vm: SmbBrowserViewModel = viewModel(
        factory = simpleViewModelFactory { SmbBrowserViewModel(container, connection) },
    )
    val state by vm.state.collectAsState()
    val properties by vm.properties.collectAsState()

    BackHandler {
        if (!vm.handleBack()) onBack()
    }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.uploadUris(uris)
    }

    var showNewFolder by remember { mutableStateOf(false) }
    var renameEntry by remember { mutableStateOf<SmbEntry?>(null) }
    var deleteEntries by remember { mutableStateOf<List<SmbEntry>?>(null) }
    var menuForRel by remember { mutableStateOf<String?>(null) }
    var topMenu by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }

    val visibleEntries = remember(state.entries, state.sort, state.ascending) {
        state.visibleEntries
    }
    val selectedEntries = state.entries.filter { it.relPath in state.selected }

    Scaffold(
        topBar = {
            if (state.selectionMode) {
                ProvodnikTopBar(
                    title = "Выбрано: ${state.selected.size}",
                    subtitle = connection.label,
                    onBack = { vm.exitSelection() },
                    actions = {
                        TextButton(onClick = { vm.selectAll() }) { Text("Все") }
                    },
                )
            } else {
                ProvodnikTopBar(
                    title = connection.label,
                    subtitle = connection.location,
                    onBack = { if (!vm.handleBack()) onBack() },
                    actions = {
                        Box {
                            IconButton(onClick = { topMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Сортировка")
                            }
                            DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                                for (key in SortKey.entries) {
                                    MenuAction(
                                        text = key.title + if (state.sort == key) "  ✓" else "",
                                        icon = smbSortIcon(key),
                                        onClick = { vm.setSort(key) },
                                    )
                                }
                                MenuAction(
                                    text = if (state.ascending) "По возрастанию" else "По убыванию",
                                    icon = if (state.ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    onClick = { vm.toggleSortDirection() },
                                )
                                MenuAction("Обновить", Icons.Rounded.Refresh) {
                                    topMenu = false
                                    vm.refresh()
                                }
                            }
                        }
                        TransfersAction()
                    },
                )
            }
        },
        bottomBar = {
            if (state.selectionMode) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmbActionButton(
                            icon = Icons.Rounded.Delete,
                            label = "Удалить",
                            destructive = true,
                            onClick = { if (selectedEntries.isNotEmpty()) deleteEntries = selectedEntries },
                        )
                        if (selectedEntries.size == 1) {
                            val one = selectedEntries.first()
                            if (!one.isDir) {
                                SmbActionButton(Icons.Rounded.Download, "Скачать", { vm.download(one) })
                            }
                            SmbActionButton(Icons.Rounded.DriveFileRenameOutline, "Переименовать", { renameEntry = one })
                            SmbActionButton(Icons.Rounded.Info, "Свойства", { vm.showProperties(one) })
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!state.selectionMode) {
                Box {
                    FloatingActionButton(
                        onClick = { fabMenu = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Добавить")
                    }
                    DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                        MenuAction("Загрузить файлы с телефона", Icons.Rounded.Upload) {
                            fabMenu = false
                            uploadLauncher.launch(arrayOf("*/*"))
                        }
                        MenuAction("Новая папка", Icons.Rounded.CreateNewFolder) {
                            fabMenu = false
                            showNewFolder = true
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(state.breadcrumbs, key = { _, item -> item.second }) { index, crumb ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { vm.openPath(crumb.second) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = crumb.first,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (index == state.breadcrumbs.lastIndex) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (index < state.breadcrumbs.lastIndex) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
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
                                title = "Не удалось открыть сетевую папку",
                                text = state.error ?: "",
                            )
                            Button(onClick = vm::refresh) { Text("Повторить") }
                        }
                    }
                    visibleEntries.isEmpty() -> {
                        EmptyState(
                            icon = Icons.Rounded.FolderOpen,
                            title = "Папка пуста",
                            text = "Загрузите файлы с телефона или создайте папку кнопкой «+».",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 96.dp),
                        ) {
                            items(visibleEntries, key = { it.relPath }) { entry ->
                                val isSelected = entry.relPath in state.selected
                                Box(Modifier.fillMaxWidth()) {
                                    FileRow(
                                        name = entry.name,
                                        meta = entryMeta(entry),
                                        kind = entry.kind,
                                        selectionMode = state.selectionMode,
                                        selected = isSelected,
                                        onClick = {
                                            if (state.selectionMode) vm.toggleSelect(entry.relPath) else vm.openEntry(entry)
                                        },
                                        onLongClick = {
                                            if (!state.selectionMode) vm.toggleSelect(entry.relPath)
                                        },
                                        onMoreClick = if (state.selectionMode) null else ({ menuForRel = entry.relPath }),
                                    )
                                    if (menuForRel == entry.relPath) {
                                        DropdownMenu(expanded = true, onDismissRequest = { menuForRel = null }) {
                                            MenuAction(
                                                "Открыть",
                                                if (entry.isDir) Icons.Rounded.FolderOpen else Icons.Rounded.FileOpen,
                                            ) {
                                                menuForRel = null
                                                vm.openEntry(entry)
                                            }
                                            if (!entry.isDir) {
                                                MenuAction("Скачать в «Загрузки»", Icons.Rounded.Download) {
                                                    menuForRel = null
                                                    vm.download(entry)
                                                }
                                            }
                                            MenuAction("Переименовать", Icons.Rounded.DriveFileRenameOutline) {
                                                menuForRel = null
                                                renameEntry = entry
                                            }
                                            MenuAction("Удалить", Icons.Rounded.Delete, destructive = true) {
                                                menuForRel = null
                                                deleteEntries = listOf(entry)
                                            }
                                            MenuAction("Свойства", Icons.Rounded.Info) {
                                                menuForRel = null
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

    if (showNewFolder) {
        TextInputDialog(
            title = "Новая папка",
            label = "Имя папки",
            initial = "Новая папка",
            confirmText = "Создать",
            validator = { validateFileName(it) },
            onDismiss = { showNewFolder = false },
            onConfirm = {
                showNewFolder = false
                vm.mkdir(it)
            },
        )
    }
    renameEntry?.let { entry ->
        TextInputDialog(
            title = "Переименовать",
            label = "Новое имя",
            initial = entry.name,
            confirmText = "Сохранить",
            validator = { validateFileName(it) },
            onDismiss = { renameEntry = null },
            onConfirm = {
                renameEntry = null
                vm.rename(entry, it)
            },
        )
    }
    deleteEntries?.let { entries ->
        ConfirmDialog(
            title = "Удалить безвозвратно?",
            text = if (entries.size == 1) {
                "Удалить «${entries[0].name}» из сетевой папки? Это действие нельзя отменить."
            } else {
                "Удалить объектов: ${entries.size} из сетевой папки? Это действие нельзя отменить."
            },
            confirmText = "Удалить",
            onDismiss = { deleteEntries = null },
            onConfirm = {
                deleteEntries = null
                vm.deleteEntries(entries)
            },
        )
    }
    properties?.let { p ->
        PropertiesDialog(p.title, p.rows.orEmpty(), vm::dismissProperties)
    }
}
