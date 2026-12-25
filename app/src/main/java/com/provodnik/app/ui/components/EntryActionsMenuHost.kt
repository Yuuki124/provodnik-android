package com.provodnik.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import com.provodnik.app.data.FileKind
import com.provodnik.app.data.LocalEntry

@Composable
fun EntryActionsMenuHost(
    entry: LocalEntry,
    hasPc: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onZip: () -> Unit,
    onUnzip: () -> Unit,
    onSendToPc: () -> Unit,
    onProperties: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        MenuAction(
            text = "Открыть",
            icon = if (entry.isDir) Icons.Rounded.FolderOpen else Icons.Rounded.FileOpen,
            onClick = {
                onDismiss()
                onOpen()
            },
        )
        if (!entry.isDir) {
            MenuAction("Поделиться", Icons.Rounded.Share) {
                onDismiss()
                onShare()
            }
        }
        MenuAction("Переименовать", Icons.Rounded.DriveFileRenameOutline) {
            onDismiss()
            onRename()
        }
        MenuAction("Копировать", Icons.Rounded.ContentCopy) {
            onDismiss()
            onCopy()
        }
        MenuAction("Вырезать", Icons.Rounded.ContentCut) {
            onDismiss()
            onCut()
        }
        if (entry.kind == FileKind.ARCHIVE && entry.name.endsWith(".zip", ignoreCase = true)) {
            MenuAction("Распаковать", Icons.Rounded.Unarchive) {
                onDismiss()
                onUnzip()
            }
        }
        if (hasPc && !entry.isDir) {
            MenuAction("Отправить на ПК", Icons.AutoMirrored.Rounded.Send) {
                onDismiss()
                onSendToPc()
            }
        }
        MenuAction("Сжать в ZIP", Icons.Rounded.FolderZip) {
            onDismiss()
            onZip()
        }
        MenuAction("Удалить", Icons.Rounded.Delete, destructive = true) {
            onDismiss()
            onDelete()
        }
        MenuAction("Свойства", Icons.Rounded.Info) {
            onDismiss()
            onProperties()
        }
    }
}
