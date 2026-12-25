package com.provodnik.app.ui.home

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.FileActions
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.LocalEntry
import com.provodnik.app.data.StorageInfo
import com.provodnik.app.data.StorageRoot
import com.provodnik.app.ui.components.AppBottomBar
import com.provodnik.app.ui.components.CategoryTile
import com.provodnik.app.ui.components.EmptyState
import com.provodnik.app.ui.components.FileRow
import com.provodnik.app.ui.components.IconBadge
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.LocalThumbnail
import com.provodnik.app.ui.components.PermissionBanner
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.SectionHeader
import com.provodnik.app.ui.components.StorageCard
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.categoryColor
import com.provodnik.app.ui.components.categoryIcon
import com.provodnik.app.ui.components.entryMeta
import com.provodnik.app.ui.components.rememberAllFilesAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun CategoryRow(
    items: List<CategoryType>,
    onOpenCategory: (CategoryType) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (type in items) {
            CategoryTile(
                title = type.title,
                icon = categoryIcon(type),
                color = categoryColor(type),
                onClick = { onOpenCategory(type) },
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
            )
        }
    }
}

@Composable
fun HomeScreen(
    onNavigateTab: (String) -> Unit,
    onOpenLocal: (String) -> Unit,
    onOpenCategory: (CategoryType) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNetwork: () -> Unit,
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val (hasAccess, requestAccess) = rememberAllFilesAccess()

    var roots by remember { mutableStateOf<List<StorageRoot>>(emptyList()) }
    var infos by remember { mutableStateOf<Map<String, StorageInfo>>(emptyMap()) }
    var recent by remember { mutableStateOf<List<LocalEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshKey++
    }

    LaunchedEffect(hasAccess, refreshKey) {
        loading = true
        val data = withContext(Dispatchers.IO) {
            val loadedRoots = container.repo.storageRoots()
            val loadedInfos = loadedRoots.associate { root ->
                root.path to container.repo.storageInfo(root)
            }
            val loadedRecent = if (hasAccess) {
                runCatching { container.repo.category(CategoryType.RECENT).take(6) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            Triple(loadedRoots, loadedInfos, loadedRecent)
        }
        roots = data.first
        infos = data.second
        recent = data.third
        loading = false
    }

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = "Проводник",
                subtitle = "Файлы, сеть и обмен с ПК",
                actions = { TransfersAction() },
            )
        },
        bottomBar = { AppBottomBar("home", onNavigateTab) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(
                    onClick = onOpenSearch,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Поиск по файлам",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            if (!hasAccess) {
                item { PermissionBanner(onRequest = requestAccess) }
            }

            item {
                Column {
                    SectionHeader(
                        title = "Категории",
                        actionText = "Все файлы",
                        onAction = { onNavigateTab("files") },
                    )
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryRow(
                            listOf(
                                CategoryType.IMAGES,
                                CategoryType.VIDEOS,
                                CategoryType.AUDIO,
                                CategoryType.DOCUMENTS,
                            ),
                            onOpenCategory,
                        )
                        CategoryRow(
                            listOf(
                                CategoryType.DOWNLOADS,
                                CategoryType.APK,
                                CategoryType.ARCHIVES,
                                CategoryType.RECENT,
                            ),
                            onOpenCategory,
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Хранилища")
                    if (roots.isEmpty() && loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        for (root in roots) {
                            val info = infos[root.path] ?: StorageInfo(root, 0L, 0L, emptyList())
                            StorageCard(info = info, onClick = { onOpenLocal(root.path) })
                        }
                    }
                }
            }

            if (hasAccess && recent.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Недавние файлы",
                        actionText = "Все",
                        onAction = { onOpenCategory(CategoryType.RECENT) },
                    )
                }
                items(recent, key = { it.path }) { entry ->
                    val leading: (@Composable () -> Unit)? = if (
                        entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO || entry.kind == FileKind.APK
                    ) {
                        { LocalThumbnail(entry.path, entry.kind, entry.lastModified) }
                    } else {
                        null
                    }
                    FileRow(
                        name = entry.name,
                        meta = entryMeta(entry),
                        kind = entry.kind,
                        onClick = {
                            if (!FileActions.openFile(context, File(entry.path))) {
                                container.messenger.show("Нет приложения для открытия этого файла")
                            }
                        },
                        leading = leading,
                    )
                }
            } else if (hasAccess && !loading) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Недавних файлов пока нет",
                        text = "Открывайте и создавайте файлы — последние из них появятся здесь.",
                    )
                }
            }

            item {
                Card(
                    onClick = onOpenNetwork,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(Icons.Rounded.Lan, Color(0xFF4C8DFF), size = 42.dp, iconSize = 24.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Сеть и обмен с ПК", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Сетевые папки SMB и Проводник на компьютере",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}
