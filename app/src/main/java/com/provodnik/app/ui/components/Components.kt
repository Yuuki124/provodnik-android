@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.provodnik.app.ui.components

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.provodnik.app.data.AllFilesAccess
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.FileItem
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.StorageInfo
import com.provodnik.app.data.ThumbnailLoader
import com.provodnik.app.data.TransferItem
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.formatShortDate
import kotlinx.coroutines.delay

fun iconForKind(kind: FileKind): ImageVector = when (kind) {
    FileKind.FOLDER -> Icons.Rounded.Folder
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.VIDEO -> Icons.Rounded.Movie
    FileKind.AUDIO -> Icons.Rounded.MusicNote
    FileKind.PDF -> Icons.Rounded.PictureAsPdf
    FileKind.DOCUMENT -> Icons.Rounded.Description
    FileKind.TEXT -> Icons.Rounded.TextSnippet
    FileKind.SPREADSHEET -> Icons.Rounded.TableChart
    FileKind.PRESENTATION -> Icons.Rounded.Slideshow
    FileKind.CODE -> Icons.Rounded.Code
    FileKind.ARCHIVE -> Icons.Rounded.FolderZip
    FileKind.APK -> Icons.Rounded.Android
    FileKind.OTHER -> Icons.Rounded.InsertDriveFile
}

fun fileKindColor(kind: FileKind): Color = when (kind) {
    FileKind.FOLDER -> Color(0xFFE8A93A)
    FileKind.IMAGE -> Color(0xFF3DAE7C)
    FileKind.VIDEO -> Color(0xFFE06C75)
    FileKind.AUDIO -> Color(0xFFB57EDC)
    FileKind.PDF -> Color(0xFFE5484D)
    FileKind.DOCUMENT -> Color(0xFF4C8DFF)
    FileKind.TEXT -> Color(0xFF7F8C9A)
    FileKind.SPREADSHEET -> Color(0xFF2E9E6B)
    FileKind.PRESENTATION -> Color(0xFFE8833A)
    FileKind.CODE -> Color(0xFF4FB3BF)
    FileKind.ARCHIVE -> Color(0xFFA878E0)
    FileKind.APK -> Color(0xFF3DDC84)
    FileKind.OTHER -> Color(0xFF9AA4B2)
}

fun categoryIcon(category: CategoryType): ImageVector = when (category) {
    CategoryType.IMAGES -> Icons.Rounded.Image
    CategoryType.VIDEOS -> Icons.Rounded.Movie
    CategoryType.AUDIO -> Icons.Rounded.MusicNote
    CategoryType.DOCUMENTS -> Icons.Rounded.Description
    CategoryType.DOWNLOADS -> Icons.Rounded.FolderOpen
    CategoryType.APK -> Icons.Rounded.Android
    CategoryType.ARCHIVES -> Icons.Rounded.FolderZip
    CategoryType.RECENT -> Icons.Rounded.History
}

fun categoryColor(category: CategoryType): Color = when (category) {
    CategoryType.IMAGES -> Color(0xFF3DAE7C)
    CategoryType.VIDEOS -> Color(0xFFE06C75)
    CategoryType.AUDIO -> Color(0xFFB57EDC)
    CategoryType.DOCUMENTS -> Color(0xFF4C8DFF)
    CategoryType.DOWNLOADS -> Color(0xFFE8A93A)
    CategoryType.APK -> Color(0xFF3DDC84)
    CategoryType.ARCHIVES -> Color(0xFFA878E0)
    CategoryType.RECENT -> Color(0xFF4FB3BF)
}

private fun storageBucketColor(label: String): Color = when (label) {
    "Изображения" -> Color(0xFF3DAE7C)
    "Видео" -> Color(0xFFE06C75)
    "Аудио" -> Color(0xFFB57EDC)
    "Документы" -> Color(0xFF4C8DFF)
    "Архивы" -> Color(0xFFA878E0)
    "Приложения" -> Color(0xFF3DDC84)
    else -> Color(0xFF8B96A5)
}

@Composable
fun IconBadge(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 26.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun FileIconBadge(
    kind: FileKind,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 26.dp,
) {
    IconBadge(iconForKind(kind), fileKindColor(kind), modifier, size, iconSize)
}

@Composable
fun LocalThumbnail(
    path: String,
    kind: FileKind,
    version: Long,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 26.dp,
) {
    val context = LocalContext.current
    val initial = remember(path, version, kind) { ThumbnailLoader.peekMemory(path, kind, version) }
    val bitmap by produceState<ImageBitmap?>(initialValue = initial, key1 = path, key2 = version, key3 = kind) {
        if (value == null) {
            // Небольшая задержка: при быстром пролистывании элементы, ушедшие за экран,
            // отменяются до тяжёлого декодирования миниатюры.
            delay(130)
            value = ThumbnailLoader.load(context, path, kind, version)
        }
    }
    val loaded = bitmap
    if (loaded != null && (kind == FileKind.IMAGE || kind == FileKind.VIDEO || kind == FileKind.APK)) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp)),
        )
    } else {
        FileIconBadge(kind, modifier, size, iconSize)
    }
}

fun entryMeta(item: FileItem): String {
    val date = if (item.lastModified > 0L) " · ${formatShortDate(item.lastModified)}" else ""
    return if (item.isDir) "Папка$date" else "${formatBytes(item.size)}$date"
}

@Composable
fun ProvodnikTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(58.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            } else {
                Spacer(Modifier.width(14.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
fun AppBottomBar(current: String, onNavigate: (String) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBarItem(
            selected = current == "home",
            onClick = { onNavigate("home") },
            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
            label = { Text("Главная") },
        )
        NavigationBarItem(
            selected = current == "files",
            onClick = { onNavigate("files") },
            icon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
            label = { Text("Файлы") },
        )
        NavigationBarItem(
            selected = current == "network",
            onClick = { onNavigate("network") },
            icon = { Icon(Icons.Rounded.Lan, contentDescription = null) },
            label = { Text("Сеть") },
        )
        NavigationBarItem(
            selected = current == "settings",
            onClick = { onNavigate("settings") },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text("Настройки") },
        )
    }
}

@Composable
fun TransfersAction() {
    val container = LocalContainer.current
    val items by container.transfers.items.collectAsState()
    val openTransfers = LocalOpenTransfers.current
    if (items.isNotEmpty()) {
        val active = items.count { !it.done }
        IconButton(onClick = openTransfers) {
            BadgedBox(
                badge = {
                    Badge {
                        Text(if (active > 0) active.toString() else items.size.toString())
                    }
                },
            ) {
                Icon(Icons.Rounded.SwapVert, contentDescription = "Передачи")
            }
        }
    }
}

@Composable
fun SelectionCircle(selected: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) color else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Выбрано",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(15.dp),
            )
        } else {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline),
            )
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
            )
        }
    }
}

@Composable
fun FileRow(
    name: String,
    meta: String,
    kind: FileKind,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onMoreClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else FileIconBadge(kind)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selectionMode) {
            Spacer(Modifier.width(8.dp))
            SelectionCircle(selected)
        } else if (onMoreClick != null) {
            IconButton(onClick = onMoreClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Действия",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun FileGridItem(
    name: String,
    meta: String,
    kind: FileKind,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onMoreClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (leading != null) leading() else FileIconBadge(kind, size = 66.dp, iconSize = 36.dp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (selectionMode) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    SelectionCircle(selected)
                }
            } else if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(32.dp),
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Действия",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionText)
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, size = 64.dp, iconSize = 32.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun StorageBar(info: StorageInfo, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(track),
    ) {
        if (info.totalBytes > 0L) {
            val used = info.usedBytes
            val free = info.freeBytes.coerceAtLeast(0L)
            for (bucket in info.buckets.sortedByDescending { it.bytes }) {
                if (bucket.bytes > 0L) {
                    Box(
                        Modifier
                            .weight(bucket.bytes.toFloat())
                            .fillMaxHeight()
                            .background(storageBucketColor(bucket.label)),
                    )
                }
            }
            val known = info.buckets.sumOf { it.bytes }
            val other = (used - known).coerceAtLeast(0L)
            if (other > 0L) {
                Box(
                    Modifier
                        .weight(other.toFloat())
                        .fillMaxHeight()
                        .background(Color(0xFF8B96A5)),
                )
            }
            if (free > 0L) {
                Box(
                    Modifier
                        .weight(free.toFloat())
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
fun StorageCard(
    info: StorageInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    icon = if (info.root.removable) Icons.Rounded.SdCard else Icons.Rounded.Storage,
                    color = if (info.root.removable) Color(0xFFE8A93A) else Color(0xFF4C8DFF),
                    size = 42.dp,
                    iconSize = 24.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(info.root.label, style = MaterialTheme.typography.titleMedium)
                    if (info.totalBytes > 0L) {
                        Text(
                            "Занято ${formatBytes(info.usedBytes)} из ${formatBytes(info.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            "Хранилище недоступно",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            StorageBar(info)
            if (info.totalBytes > 0L) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Свободно: ${formatBytes(info.freeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun CategoryTile(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconBadge(icon, color, size = 42.dp, iconSize = 24.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun rememberAllFilesAccess(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(AllFilesAccess.hasAccess(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = AllFilesAccess.hasAccess(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = AllFilesAccess.hasAccess(context)
    }
    val request: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            AllFilesAccess.openSettings(context)
        } else {
            launcher.launch(AllFilesAccess.legacyPermissions)
        }
    }
    return granted to request
}

@Composable
fun PermissionBanner(onRequest: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Нужен доступ ко всем файлам",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Разрешите Проводнику доступ к хранилищу, чтобы видеть папки, копировать, переименовывать и удалять файлы.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRequest) {
                Text("Разрешить доступ")
            }
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    confirmText: String = "Готово",
    hint: String? = null,
    validator: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = { Text(label) },
                placeholder = hint?.let { { Text(it) } },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(message) } },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val message = validator(text)
                if (message != null) error = message else onConfirm(text.trim())
            }) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "Удалить",
    destructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
            }) {
                Text(
                    confirmText,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
fun PropertiesDialog(
    title: String,
    rows: List<Pair<String, String>>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                for ((label, value) in rows) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}

@Composable
fun TransfersDialog(items: List<TransferItem>, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Передачи") },
        text = {
            if (items.isEmpty()) {
                Text("Нет активных или завершённых передач.")
            } else {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    for (item in items) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(8.dp))
                                when {
                                    item.failed -> Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    item.done -> Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF3DAE7C),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (item.detail.isNotBlank()) {
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!item.done) {
                                Spacer(Modifier.height(4.dp))
                                val progress = item.progress
                                if (progress != null) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
        dismissButton = {
            if (items.any { it.done }) {
                TextButton(onClick = { container.transfers.clearFinished() }) { Text("Очистить завершённые") }
            }
        },
    )
}

@Composable
fun MenuAction(
    text: String,
    icon: ImageVector,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onClick,
        enabled = enabled,
    )
}
