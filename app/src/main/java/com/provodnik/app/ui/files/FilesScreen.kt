package com.provodnik.app.ui.files

import android.os.Environment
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.StorageInfo
import com.provodnik.app.data.StorageRoot
import com.provodnik.app.ui.components.AppBottomBar
import com.provodnik.app.ui.components.IconBadge
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.PermissionBanner
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.SectionHeader
import com.provodnik.app.ui.components.StorageCard
import com.provodnik.app.ui.components.TransfersAction
import com.provodnik.app.ui.components.rememberAllFilesAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class QuickLink(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit,
)

@Composable
private fun QuickRow(link: QuickLink) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = link.onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(link.icon, link.color, size = 42.dp, iconSize = 24.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(link.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                link.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun FilesScreen(
    onNavigateTab: (String) -> Unit,
    onOpenLocal: (String) -> Unit,
    onOpenCategory: (CategoryType) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNetwork: () -> Unit,
) {
    val container = LocalContainer.current
    val (hasAccess, requestAccess) = rememberAllFilesAccess()
    var roots by remember { mutableStateOf<List<StorageRoot>>(emptyList()) }
    var infos by remember { mutableStateOf<Map<String, StorageInfo>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshKey++
    }

    LaunchedEffect(hasAccess, refreshKey) {
        loading = true
        val data = withContext(Dispatchers.IO) {
            val loadedRoots = container.repo.storageRoots()
            val loadedInfos = loadedRoots.associate { root -> root.path to container.repo.storageInfo(root) }
            loadedRoots to loadedInfos
        }
        roots = data.first
        infos = data.second
        loading = false
    }

    val base = Environment.getExternalStorageDirectory().absolutePath
    val quickLinks = listOf(
        QuickLink("Загрузки", "Скачанные файлы", Icons.Rounded.Download, Color(0xFFE8A93A)) { onOpenLocal("$base/Download") },
        QuickLink("Документы", "Тексты, PDF, таблицы", Icons.Rounded.Description, Color(0xFF4C8DFF)) { onOpenLocal("$base/Documents") },
        QuickLink("Изображения", "Фото и картинки", Icons.Rounded.Image, Color(0xFF3DAE7C)) { onOpenLocal("$base/Pictures") },
        QuickLink("Музыка", "Аудиофайлы", Icons.Rounded.MusicNote, Color(0xFFB57EDC)) { onOpenLocal("$base/Music") },
        QuickLink("Видео", "Фильмы и ролики", Icons.Rounded.Movie, Color(0xFFE06C75)) { onOpenLocal("$base/Movies") },
        QuickLink("Камера", "Снимки DCIM", Icons.Rounded.FolderOpen, Color(0xFFE8833A)) { onOpenLocal("$base/DCIM") },
        QuickLink("Недавние файлы", "Последние изменения", Icons.Rounded.History, Color(0xFF4FB3BF)) { onOpenCategory(CategoryType.RECENT) },
    )

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = "Файлы",
                subtitle = "Локальные хранилища и папки",
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "Поиск")
                    }
                    TransfersAction()
                },
            )
        },
        bottomBar = { AppBottomBar("files", onNavigateTab) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!hasAccess) {
                item { PermissionBanner(onRequest = requestAccess) }
            }

            item {
                SectionHeader(title = "Хранилища")
            }
            if (roots.isEmpty() && loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(roots.size) { index ->
                    val root = roots[index]
                    val info = infos[root.path] ?: StorageInfo(root, 0L, 0L, emptyList())
                    StorageCard(
                        info = info,
                        onClick = { onOpenLocal(root.path) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            item {
                SectionHeader(title = "Быстрый доступ")
            }
            items(quickLinks.size) { index ->
                QuickRow(quickLinks[index])
            }

            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(title = "Сеть")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenNetwork)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(Icons.Rounded.FolderOpen, Color(0xFF4C8DFF), size = 42.dp, iconSize = 24.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Сетевые папки и обмен с ПК", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "SMB-ресурсы и Проводник на компьютере",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
