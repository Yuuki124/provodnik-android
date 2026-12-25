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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.SortKey
import com.provodnik.app.ui.components.ConfirmDialog
import com.provodnik.app.ui.components.EmptyState
import com.provodnik.app.ui.components.FileGridItem
import com.provodnik.app.ui.components.FileRow
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.LocalThumbnail
import com.provodnik.app.ui.components.MenuAction
import com.provodnik.app.ui.components.PermissionBanner
import com.provodnik.app.ui.components.PropertiesDialog
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.entryMeta
import com.provodnik.app.ui.components.rememberAllFilesAccess
import com.provodnik.app.ui.components.simpleViewModelFactory
import java.io.File

private fun categorySortIcon(key: SortKey): ImageVector = when (key) {
    SortKey.NAME -> Icons.Rounded.Sort
    SortKey.SIZE -> Icons.Rounded.SwapVert
    SortKey.DATE -> Icons.Rounded.AccessTime
    SortKey.TYPE -> Icons.Rounded.Category
}

@Composable
private fun CatActionButton(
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
fun CategoryScreen(
    type: CategoryType,
    onBack: () -> Unit,
    onOpenLocalFolder: (String) -> Unit,
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm: CategoryViewModel = viewModel(
        factory = simpleViewModelFactory { CategoryViewModel(container, type) },
    )
    val state by vm.state.collectAsState()
    val properties by vm.properties.collectAsState()
    val (hasAccess, requestAccess) = rememberAllFilesAccess()

    LaunchedEffect(hasAccess) {
        if (hasAccess) vm.refresh()
    }
    BackHandler {
        if (state.selectionMode) vm.exitSelection() else onBack()
    }

    var menuForPath by remember { mutableStateOf<String?>(null) }
    var topMenu by remember { mutableStateOf(false) }
    var deletePaths by remember { mutableStateOf<List<String>?>(null) }
    var selectionMore by remember { mutableStateOf(false) }
    var pcChooserPaths by remember { mutableStateOf<List<String>?>(null) }

    val visibleEntries = remember(state.entries, state.sort, state.ascending) {
        state.visibleEntries
    }
    val selectedEntries = state.entries.filter { it.path in state.selected }
    val selectedPaths = selectedEntries.map { it.path }
    val pcConnections = container.store.pcConnections()

    val openFile: (LocalEntry) -> Unit = { entry ->
        if (!FileActions.openFile(context, File(entry.path))) {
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

    Scaffold(
        topBar = {
            if (state.selectionMode) {
                ProvodnikTopBar(
                    title = "Выбрано: ${state.selected.size}",
                    subtitle = type.title,
                    onBack = { vm.exitSelection() },
                    actions = {
                        TextButton(onClick = { vm.selectAll() }) { Text("Все") }
                    },
                )
            } else {
                ProvodnikTopBar(
                    title = type.title,
                    subtitle = "Файлы на устройстве",
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = { vm.toggleGrid() }) {
                            Icon(
                                if (state.grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = "Вид",
                            )
                        }
                        Box {
                            IconButton(onClick = { topMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Сортировка")
                            }
                            DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                                for (key in SortKey.entries) {
                                    MenuAction(
                                        text = key.title + if (state.sort == key) "  ✓" else "",
                                        icon = categorySortIcon(key),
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
                        CatActionButton(Icons.Rounded.Share, "Поделиться", { sharePaths(selectedPaths) })
                        CatActionButton(Icons.Rounded.Delete, "Удалить", {
                            if (selectedPaths.isNotEmpty()) deletePaths = selectedPaths
                        }, destructive = true)
                        Box {
                            CatActionButton(Icons.Rounded.MoreVert, "Ещё", { selectionMore = true })
                            DropdownMenu(
                                expanded = selectionMore,
                                onDismissRequest = { selectionMore = false },
                            ) {
                                MenuAction("Копировать в буфер", Icons.Rounded.ContentCopy) {
                                    selectionMore = false
                                    vm.copyToClipboard(selectedPaths)
                                }
                                if (selectedEntries.size == 1) {
                                    val one = selectedEntries.first()
                                    MenuAction("Показать в папке", Icons.Rounded.FolderOpen) {
                                        selectionMore = false
                                        vm.exitSelection()
                                        onOpenLocalFolder(File(one.path).parent ?: "/")
                                    }
                                    MenuAction("Свойства", Icons.Rounded.Info) {
                                        selectionMore = false
                                        vm.showProperties(one.path)
                                    }
                                }
                                if (selectedEntries.isNotEmpty()) {
                                    MenuAction("Отправить на ПК", Icons.AutoMirrored.Rounded.Send) {
                                        selectionMore = false
                                        requestSendToPc(selectedPaths)
                                    }
                                }
                            }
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
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EmptyState(
                                icon = Icons.Rounded.ErrorOutline,
                                title = "Не удалось загрузить список",
                                text = state.error ?: "",
                            )
                            TextButton(onClick = vm::refresh) { Text("Повторить") }
                        }
                    }
                    visibleEntries.isEmpty() -> {
                        val hint = when (type) {
                            CategoryType.IMAGES -> "Фотографии и картинки появятся здесь автоматически."
                            CategoryType.VIDEOS -> "Видеофайлы на устройстве появятся здесь автоматически."
                            CategoryType.AUDIO -> "Музыка и другие аудиофайлы появятся здесь автоматически."
                            CategoryType.DOCUMENTS -> "Документы, таблицы и презентации появятся здесь автоматически."
                            CategoryType.DOWNLOADS -> "Скачанные файлы из папки Download появятся здесь."
                            CategoryType.APK -> "Установочные пакеты приложений появятся здесь."
                            CategoryType.ARCHIVES -> "Архивы ZIP, RAR, 7Z и другие появятся здесь."
                            CategoryType.RECENT -> "Открывайте и создавайте файлы — последние из них появятся здесь."
                        }
                        EmptyState(
                            icon = Icons.Rounded.FolderOpen,
                            title = "Здесь пока пусто",
                            text = hint,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    state.grid -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 24.dp),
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
                                        onClick = { if (state.selectionMode) vm.toggleSelect(entry.path) else openFile(entry) },
                                        onLongClick = { if (!state.selectionMode) vm.toggleSelect(entry.path) },
                                        onMoreClick = if (state.selectionMode) null else ({ menuForPath = entry.path }),
                                        leading = gridLeading,
                                    )
                                    if (menuForPath == entry.path) {
                                        CategoryEntryMenu(
                                            entry = entry,
                                            hasPc = pcConnections.isNotEmpty(),
                                            onDismiss = { menuForPath = null },
                                            onOpen = { openFile(entry) },
                                            onShare = { sharePaths(listOf(entry.path)) },
                                            onShowInFolder = { onOpenLocalFolder(File(entry.path).parent ?: "/") },
                                            onCopy = { vm.copyToClipboard(listOf(entry.path)) },
                                            onSendToPc = { requestSendToPc(listOf(entry.path)) },
                                            onDelete = { deletePaths = listOf(entry.path) },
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
                            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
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
                                        onClick = { if (state.selectionMode) vm.toggleSelect(entry.path) else openFile(entry) },
                                        onLongClick = { if (!state.selectionMode) vm.toggleSelect(entry.path) },
                                        onMoreClick = if (state.selectionMode) null else ({ menuForPath = entry.path }),
                                        leading = leading,
                                    )
                                    if (menuForPath == entry.path) {
                                        CategoryEntryMenu(
                                            entry = entry,
                                            hasPc = pcConnections.isNotEmpty(),
                                            onDismiss = { menuForPath = null },
                                            onOpen = { openFile(entry) },
                                            onShare = { sharePaths(listOf(entry.path)) },
                                            onShowInFolder = { onOpenLocalFolder(File(entry.path).parent ?: "/") },
                                            onCopy = { vm.copyToClipboard(listOf(entry.path)) },
                                            onSendToPc = { requestSendToPc(listOf(entry.path)) },
                                            onDelete = { deletePaths = listOf(entry.path) },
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
                dismissButton = { TextButton(onClick = vm::dismissProperties) { Text("Отмена") } },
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
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(pc.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    pc.baseUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pcChooserPaths = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun CategoryEntryMenu(
    entry: LocalEntry,
    hasPc: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onShowInFolder: () -> Unit,
    onCopy: () -> Unit,
    onSendToPc: () -> Unit,
    onDelete: () -> Unit,
    onProperties: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        MenuAction("Открыть", Icons.Rounded.FileOpen) { onDismiss(); onOpen() }
        MenuAction("Поделиться", Icons.Rounded.Share) { onDismiss(); onShare() }
        MenuAction("Показать в папке", Icons.Rounded.FolderOpen) { onDismiss(); onShowInFolder() }
        MenuAction("Копировать в буфер", Icons.Rounded.ContentCopy) { onDismiss(); onCopy() }
        if (hasPc) {
            MenuAction("Отправить на ПК", Icons.AutoMirrored.Rounded.Send) { onDismiss(); onSendToPc() }
        }
        MenuAction("Удалить", Icons.Rounded.Delete, destructive = true) { onDismiss(); onDelete() }
        MenuAction("Свойства", Icons.Rounded.Info) { onDismiss(); onProperties() }
    }
}
