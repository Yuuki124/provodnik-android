package com.provodnik.app.ui.files

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.validateFileName
import com.provodnik.app.ui.components.ConfirmDialog
import com.provodnik.app.ui.components.EmptyState
import com.provodnik.app.ui.components.EntryActionsMenuHost
import com.provodnik.app.ui.components.FileGridItem
import com.provodnik.app.ui.components.FileRow
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.LocalThumbnail
import com.provodnik.app.ui.components.MenuAction
import com.provodnik.app.ui.components.PermissionBanner
import com.provodnik.app.ui.components.PropertiesDialog
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.TextInputDialog
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.entryMeta
import com.provodnik.app.ui.components.rememberAllFilesAccess
import com.provodnik.app.ui.components.simpleViewModelFactory
import java.io.File

private fun sortIcon(key: SortKey): ImageVector = when (key) {
    SortKey.NAME -> Icons.Rounded.Sort
    SortKey.SIZE -> Icons.Rounded.SwapVert
    SortKey.DATE -> Icons.Rounded.AccessTime
    SortKey.TYPE -> Icons.Rounded.Category
}

@Composable
private fun SelectionActionButton(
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
private fun SelectionBottomBar(
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    more: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionActionButton(Icons.Rounded.ContentCopy, "Копировать", onCopy)
            SelectionActionButton(Icons.Rounded.ContentCut, "Вырезать", onCut)
            SelectionActionButton(Icons.Rounded.Delete, "Удалить", onDelete, destructive = true)
            more()
        }
    }
}

@Composable
fun LocalBrowserScreen(initialPath: String, onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm: LocalBrowserViewModel = viewModel(
        factory = simpleViewModelFactory { LocalBrowserViewModel(container, initialPath) },
    )
    val state by vm.state.collectAsState()
    val clipboard by container.clipboard.state.collectAsState()
    val properties by vm.properties.collectAsState()
    val (hasAccess, requestAccess) = rememberAllFilesAccess()

    LaunchedEffect(hasAccess) {
        if (hasAccess) vm.refresh()
    }
    BackHandler {
        if (!vm.handleBack()) onBack()
    }

    var showNewFolder by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var renamePath by remember { mutableStateOf<String?>(null) }
    var deletePaths by remember { mutableStateOf<List<String>?>(null) }
    var menuForPath by remember { mutableStateOf<String?>(null) }
    var topMenu by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }
    var selectionMore by remember { mutableStateOf(false) }
    var pcChooserPaths by remember { mutableStateOf<List<String>?>(null) }

    val visibleEntries = remember(state.entries, state.query, state.sort, state.ascending) {
        state.visibleEntries
    }
    val selectedEntries = state.entries.filter { it.path in state.selected }
    val selectedPaths = selectedEntries.map { it.path }
    val pcConnections = container.store.pcConnections()

    val openFile: (LocalEntry) -> Unit = { entry ->
        if (entry.isDir) {
            vm.openPath(entry.path)
        } else if (!FileActions.openFile(context, File(entry.path))) {
            container.messenger.show("Нет приложения для открытия этого файла")
        }
    }
    val sharePaths: (List<String>) -> Unit = { paths ->
        if (!FileActions.shareFiles(context, paths.map { File(it) })) {
            container.messenger.show("Не удалось поделиться: выберите файлы")
        }
    }
    val requestSendToPc: (List<String>) -> Unit = { paths ->
        if (paths.isEmpty()) {
            container.messenger.show("Нет файлов для отправки")
        } else if (container.store.pcConnections().isEmpty()) {
            container.messenger.show("Сначала подключите компьютер: «Сеть» → «Подключить ПК»")
        } else {
            pcChooserPaths = paths
        }
    }

    val topBar: @Composable () -> Unit = {
        if (state.selectionMode) {
            ProvodnikTopBar(
                title = "Выбрано: ${state.selected.size}",
                subtitle = state.currentDirName,
                onBack = { vm.exitSelection() },
                actions = {
                    TextButton(onClick = { vm.selectAll() }) {
                        Text("Все")
                    }
                },
            )
        } else {
            ProvodnikTopBar(
                title = state.currentDirName,
                subtitle = state.currentPath,
                onBack = { if (!vm.handleBack()) onBack() },
                actions = {
                    IconButton(onClick = { vm.toggleSearch() }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Поиск в папке")
                    }
                    IconButton(onClick = { vm.toggleGrid() }) {
                        Icon(
                            if (state.grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Вид",
                        )
                    }
                    Box {
                        IconButton(onClick = { topMenu = true }) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Сортировка и меню")
                        }
                        DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                            Text(
                                "Сортировка",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                            for (key in SortKey.entries) {
                                MenuAction(
                                    text = key.title + if (state.sort == key) "  ✓" else "",
                                    icon = sortIcon(key),
                                    onClick = { vm.setSort(key) },
                                )
                            }
                            MenuAction(
                                text = if (state.ascending) "По возрастанию" else "По убыванию",
                                icon = if (state.ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                onClick = { vm.toggleSortDirection() },
                            )
                            MenuAction(
                                text = if (state.showHidden) "Скрыть скрытые" else "Показать скрытые",
                                icon = if (state.showHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                onClick = {
                                    vm.toggleHidden()
                                    topMenu = false
                                },
                            )
                            MenuAction(
                                text = "Обновить",
                                icon = Icons.Rounded.Refresh,
                                onClick = {
                                    vm.refresh()
                                    topMenu = false
                                },
                            )
                        }
                    }
                    TransfersAction()
                },
            )
        }
    }

    Scaffold(
        topBar = topBar,
        bottomBar = {
            if (state.selectionMode) {
                SelectionBottomBar(
                    onCopy = { if (selectedPaths.isNotEmpty()) vm.copyToClipboard(selectedPaths) },
                    onCut = { if (selectedPaths.isNotEmpty()) vm.cutToClipboard(selectedPaths) },
                    onDelete = { if (selectedPaths.isNotEmpty()) deletePaths = selectedPaths },
                    more = {
                        Box {
                            SelectionActionButton(Icons.Rounded.MoreVert, "Ещё", { selectionMore = true })
                            DropdownMenu(
                                expanded = selectionMore,
                                onDismissRequest = { selectionMore = false },
                            ) {
                                if (selectedEntries.size == 1) {
                                    val one = selectedEntries.first()
                                    MenuAction(
                                        "Переименовать",
                                        Icons.Rounded.DriveFileRenameOutline,
                                    ) {
                                        selectionMore = false
                                        renamePath = one.path
                                    }
                                    MenuAction(
                                        "Распаковать",
                                        Icons.Rounded.Unarchive,
                                        enabled = one.kind == FileKind.ARCHIVE && one.name.endsWith(".zip", ignoreCase = true),
                                        onClick = {
                                            selectionMore = false
                                            vm.unzip(one.path)
                                        },
                                    )
                                    MenuAction("Свойства", Icons.Rounded.Info) {
                                        selectionMore = false
                                        vm.showProperties(one.path)
                                    }
                                }
                                MenuAction("Поделиться", Icons.Rounded.Share) {
                                    selectionMore = false
                                    sharePaths(selectedPaths)
                                }
                                MenuAction("Сжать в ZIP", Icons.Rounded.FolderZip) {
                                    selectionMore = false
                                    vm.zip(selectedPaths)
                                }
                                val filesForPc = selectedEntries.filter { !it.isDir }.map { it.path }
                                if (filesForPc.isNotEmpty()) {
                                    MenuAction("Отправить на ПК", Icons.AutoMirrored.Rounded.Send) {
                                        selectionMore = false
                                        requestSendToPc(filesForPc)
                                    }
                                }
                            }
                        }
                    },
                )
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
                        Icon(Icons.Rounded.Add, contentDescription = "Создать")
                    }
                    DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                        MenuAction("Новая папка", Icons.Rounded.CreateNewFolder) {
                            fabMenu = false
                            showNewFolder = true
                        }
                        MenuAction("Новый текстовый файл", Icons.Rounded.NoteAdd) {
                            fabMenu = false
                            showNewFile = true
                        }
                        MenuAction("Вставить", Icons.Rounded.ContentPaste, enabled = clipboard != null) {
                            fabMenu = false
                            vm.paste()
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
            if (state.searchActive) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    placeholder = { Text("Поиск в папке") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { vm.toggleSearch() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть поиск")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            } else {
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
            }

            if (!hasAccess) {
                PermissionBanner(
                    onRequest = requestAccess,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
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
                        EmptyState(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "Не удалось открыть папку",
                            text = state.error ?: "",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    visibleEntries.isEmpty() -> {
                        EmptyState(
                            icon = if (state.query.isNotBlank()) Icons.Rounded.Search else Icons.Rounded.FolderOpen,
                            title = if (state.query.isNotBlank()) "Ничего не найдено" else "Папка пуста",
                            text = if (state.query.isNotBlank()) {
                                "Попробуйте изменить запрос."
                            } else {
                                "Здесь пока нет файлов. Нажмите «+», чтобы создать папку или документ."
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    state.grid -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(visibleEntries, key = { it.path }) { entry ->
                                val isSelected = entry.path in state.selected
                                val gridLeading: (@Composable () -> Unit)? = if (
                                    entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO || entry.kind == FileKind.APK
                                ) {
                                    { LocalThumbnail(entry.path, entry.kind, entry.lastModified, size = 84.dp, iconSize = 44.dp) }
                                } else {
                                    null
                                }
                                Box(Modifier.fillMaxWidth()) {
                                    FileGridItem(
                                        name = entry.name,
                                        meta = entryMeta(entry),
                                        kind = entry.kind,
                                        selectionMode = state.selectionMode,
                                        selected = isSelected,
                                        onClick = {
                                            if (state.selectionMode) vm.toggleSelect(entry.path) else openFile(entry)
                                        },
                                        onLongClick = {
                                            if (!state.selectionMode) vm.toggleSelect(entry.path)
                                        },
                                        onMoreClick = if (state.selectionMode) null else ({ menuForPath = entry.path }),
                                        leading = gridLeading,
                                    )
                                    if (menuForPath == entry.path) {
                                        EntryActionsMenuHost(
                                            entry = entry,
                                            hasPc = pcConnections.isNotEmpty(),
                                            onDismiss = { menuForPath = null },
                                            onOpen = { openFile(entry) },
                                            onShare = { sharePaths(listOf(entry.path)) },
                                            onRename = { renamePath = entry.path },
                                            onCopy = { vm.copyToClipboard(listOf(entry.path)) },
                                            onCut = { vm.cutToClipboard(listOf(entry.path)) },
                                            onDelete = { deletePaths = listOf(entry.path) },
                                            onZip = { vm.zip(listOf(entry.path)) },
                                            onUnzip = { vm.unzip(entry.path) },
                                            onSendToPc = { requestSendToPc(listOf(entry.path)) },
                                            onProperties = { vm.showProperties(entry.path) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 96.dp),
                        ) {
                            items(visibleEntries, key = { it.path }) { entry ->
                                val isSelected = entry.path in state.selected
                                val leading: (@Composable () -> Unit)? = if (
                                    entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO || entry.kind == FileKind.APK
                                ) {
                                    { LocalThumbnail(entry.path, entry.kind, entry.lastModified) }
                                } else {
                                    null
                                }
                                Box(Modifier.fillMaxWidth()) {
                                    FileRow(
                                        name = entry.name,
                                        meta = entryMeta(entry),
                                        kind = entry.kind,
                                        selectionMode = state.selectionMode,
                                        selected = isSelected,
                                        onClick = {
                                            if (state.selectionMode) vm.toggleSelect(entry.path) else openFile(entry)
                                        },
                                        onLongClick = {
                                            if (!state.selectionMode) vm.toggleSelect(entry.path)
                                        },
                                        onMoreClick = if (state.selectionMode) null else ({ menuForPath = entry.path }),
                                        leading = leading,
                                    )
                                    if (menuForPath == entry.path) {
                                        EntryActionsMenuHost(
                                            entry = entry,
                                            hasPc = pcConnections.isNotEmpty(),
                                            onDismiss = { menuForPath = null },
                                            onOpen = { openFile(entry) },
                                            onShare = { sharePaths(listOf(entry.path)) },
                                            onRename = { renamePath = entry.path },
                                            onCopy = { vm.copyToClipboard(listOf(entry.path)) },
                                            onCut = { vm.cutToClipboard(listOf(entry.path)) },
                                            onDelete = { deletePaths = listOf(entry.path) },
                                            onZip = { vm.zip(listOf(entry.path)) },
                                            onUnzip = { vm.unzip(entry.path) },
                                            onSendToPc = { requestSendToPc(listOf(entry.path)) },
                                            onProperties = { vm.showProperties(entry.path) },
                                        )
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
                vm.createFolder(it)
            },
        )
    }
    if (showNewFile) {
        TextInputDialog(
            title = "Новый текстовый файл",
            label = "Имя файла",
            initial = "Новый документ.txt",
            confirmText = "Создать",
            validator = { validateFileName(it) },
            onDismiss = { showNewFile = false },
            onConfirm = {
                showNewFile = false
                vm.createTextFile(it)
            },
        )
    }
    renamePath?.let { path ->
        TextInputDialog(
            title = "Переименовать",
            label = "Новое имя",
            initial = File(path).name,
            confirmText = "Сохранить",
            validator = { validateFileName(it) },
            onDismiss = { renamePath = null },
            onConfirm = {
                renamePath = null
                vm.rename(path, it)
            },
        )
    }
    deletePaths?.let { paths ->
        ConfirmDialog(
            title = "Удалить безвозвратно?",
            text = if (paths.size == 1) {
                "Удалить «${File(paths[0]).name}»? Это действие нельзя отменить."
            } else {
                "Удалить объектов: ${paths.size}? Это действие нельзя отменить."
            },
            confirmText = "Удалить",
            onDismiss = { deletePaths = null },
            onConfirm = {
                deletePaths = null
                vm.deletePaths(paths)
            },
        )
    }
    properties?.let { p ->
        if (p.loading) {
            AlertDialog(
                onDismissRequest = vm::dismissProperties,
                title = { Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Подсчёт размера…")
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = vm::dismissProperties) { Text("Отмена") }
                },
            )
        } else {
            PropertiesDialog(p.title, p.rows.orEmpty(), vm::dismissProperties)
        }
    }
    pcChooserPaths?.let { paths ->
        val pcs = container.store.pcConnections()
        AlertDialog(
            onDismissRequest = { pcChooserPaths = null },
            title = { Text("Отправить на ПК") },
            text = {
                Column {
                    Text(
                        "Выберите компьютер. Если он не в сети, файлы встанут в очередь и отправятся при подключении:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    for (pc in pcs) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    pcChooserPaths = null
                                    vm.sendToPc(paths, pc)
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(pc.name, style = MaterialTheme.typography.bodyLarge)
                                Text(pc.baseUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pcChooserPaths = null }) { Text("Отмена") }
            },
        )
    }
}
