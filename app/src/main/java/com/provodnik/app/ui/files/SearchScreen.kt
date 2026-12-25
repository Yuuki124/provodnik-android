package com.provodnik.app.ui.files

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.formatBytes
import com.provodnik.app.ui.components.EmptyState
import com.provodnik.app.ui.components.FileRow
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.LocalThumbnail
import com.provodnik.app.ui.components.MenuAction
import com.provodnik.app.ui.components.PermissionBanner
import com.provodnik.app.ui.components.PropertiesDialog
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.rememberAllFilesAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SearchScreen(onBack: () -> Unit, onOpenFolder: (String) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (hasAccess, requestAccess) = rememberAllFilesAccess()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<LocalEntry>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var menuForPath by remember { mutableStateOf<String?>(null) }
    var properties by remember { mutableStateOf<Pair<String, List<Pair<String, String>>>?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query, hasAccess) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            searching = false
            searched = false
            return@LaunchedEffect
        }
        searching = true
        delay(300)
        val found = withContext(Dispatchers.IO) {
            runCatching { container.repo.search(q) }.getOrDefault(emptyList())
        }
        results = found
        searching = false
        searched = true
    }

    val openEntry: (LocalEntry) -> Unit = { entry ->
        if (!FileActions.openFile(context, File(entry.path))) {
            container.messenger.show("Нет приложения для открытия этого файла")
        }
    }

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = "Поиск",
                subtitle = "По всем файлам устройства",
                onBack = onBack,
                actions = { TransfersAction() },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text("Название файла") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            if (!hasAccess) {
                PermissionBanner(
                    onRequest = requestAccess,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    query.trim().length < 2 -> {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = "Поиск файлов",
                            text = "Введите минимум 2 символа. Поиск идёт по именам файлов во всех хранилищах устройства.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    searching -> {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                    results.isEmpty() && searched -> {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = "Ничего не найдено",
                            text = "Попробуйте изменить запрос или проверить раскладку клавиатуры.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    results.isNotEmpty() -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
                        ) {
                            items(results, key = { it.path }) { entry ->
                                val parent = File(entry.path).parent ?: "/"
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
                                        meta = "${formatBytes(entry.size)} · $parent",
                                        kind = entry.kind,
                                        onClick = { openEntry(entry) },
                                        onMoreClick = { menuForPath = entry.path },
                                        leading = leading,
                                    )
                                    if (menuForPath == entry.path) {
                                        DropdownMenu(
                                            expanded = true,
                                            onDismissRequest = { menuForPath = null },
                                        ) {
                                            MenuAction("Открыть", Icons.Rounded.FileOpen) {
                                                menuForPath = null
                                                openEntry(entry)
                                            }
                                            MenuAction("Показать в папке", Icons.Rounded.FolderOpen) {
                                                menuForPath = null
                                                onOpenFolder(parent)
                                            }
                                            MenuAction("Поделиться", Icons.Rounded.Share) {
                                                menuForPath = null
                                                if (!FileActions.shareFiles(context, listOf(File(entry.path)))) {
                                                    container.messenger.show("Не удалось поделиться файлом")
                                                }
                                            }
                                            MenuAction("Свойства", Icons.Rounded.Info) {
                                                menuForPath = null
                                                scope.launch {
                                                    val rows = withContext(Dispatchers.IO) {
                                                        container.repo.properties(File(entry.path))
                                                    }
                                                    properties = entry.name to rows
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
    }

    properties?.let { (title, rows) ->
        PropertiesDialog(title = title, rows = rows, onDismiss = { properties = null })
    }
}
