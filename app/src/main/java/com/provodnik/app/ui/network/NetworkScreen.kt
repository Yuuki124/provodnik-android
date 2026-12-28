package com.provodnik.app.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.provodnik.app.data.PcConnection
import com.provodnik.app.data.PcDiscoveryResult
import com.provodnik.app.data.SmbConnection
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.normalizeBasePath
import com.provodnik.app.network.PcDiscovery
import com.provodnik.app.network.PcLinkClient
import com.provodnik.app.network.PcLinkException
import com.provodnik.app.network.PcLinkParser
import com.provodnik.app.network.SmbConnectionException
import com.provodnik.app.network.SmbScanner
import com.provodnik.app.network.SmbSession
import com.provodnik.app.ui.components.AppBottomBar
import com.provodnik.app.ui.components.ConfirmDialog
import com.provodnik.app.ui.components.IconBadge
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.SectionHeader
import com.provodnik.app.ui.components.TransfersAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

private data class PcDialogState(
    val address: String = "",
    val login: String = "",
    val password: String = "",
    val fingerprint: String = "",
    val error: String? = null,
    val busy: Boolean = false,
)

private data class SmbDialogState(
    val label: String = "",
    val host: String = "",
    val share: String = "",
    val basePath: String = "",
    val user: String = "",
    val password: String = "",
    val domain: String = "",
    val error: String? = null,
    val busy: Boolean = false,
)

@Composable
fun NetworkScreen(
    onNavigateTab: (String) -> Unit,
    onOpenPc: (String) -> Unit,
    onOpenSmb: (String) -> Unit,
    onOpenQr: () -> Unit,
) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val runtimes by container.pcService.runtimes.collectAsState()
    val pendingUploads by container.uploads.pending.collectAsState()
    var smbList by remember { mutableStateOf(container.store.smbConnections()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        smbList = container.store.smbConnections()
    }

    var discovering by remember { mutableStateOf(false) }
    var discovered by remember { mutableStateOf<List<PcDiscoveryResult>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var scannedHosts by remember { mutableStateOf<List<String>>(emptyList()) }
    var scanDone by remember { mutableStateOf(false) }
    var pcDialog by remember { mutableStateOf<PcDialogState?>(null) }
    var smbDialog by remember { mutableStateOf<SmbDialogState?>(null) }
    var deletePc by remember { mutableStateOf<PcConnection?>(null) }
    var deleteSmb by remember { mutableStateOf<SmbConnection?>(null) }

    val qrResult by container.qrBus.result.collectAsState()
    LaunchedEffect(qrResult) {
        if (qrResult == null) return@LaunchedEffect
        val text = container.qrBus.consume() ?: return@LaunchedEffect
        val parsed = PcLinkParser.parseQr(text)
        if (parsed == null) {
            container.messenger.show("QR-код не похож на защищённую ссылку Проводника")
        } else {
            pcDialog = PcDialogState(
                address = parsed.baseUrl,
                login = parsed.login,
                password = parsed.password,
                fingerprint = parsed.fingerprint,
            )
        }
    }

    fun startDiscovery() {
        if (discovering) return
        discovering = true
        discovered = emptyList()
        scope.launch {
            val found = PcDiscovery.discover()
            discovered = found
            discovering = false
            if (found.isEmpty()) {
                container.messenger.show("Компьютеры Проводника не найдены. Убедитесь, что они в той же сети Wi-Fi и Проводник запущен.")
            }
        }
    }

    fun startSmbScan() {
        if (scanning) return
        scanning = true
        scannedHosts = emptyList()
        scanDone = false
        scope.launch {
            val hosts = SmbScanner.scanLocalNetwork()
            scannedHosts = hosts
            scanning = false
            scanDone = true
            if (hosts.isEmpty()) container.messenger.show("SMB-серверы в сети не найдены")
        }
    }

    fun submitPc() {
        val dialog = pcDialog ?: return
        if (dialog.busy) return
        val parsed = PcLinkParser.fromManualInput(
            dialog.address,
            dialog.login,
            dialog.password,
            dialog.fingerprint,
        )
        if (parsed == null) {
            pcDialog = dialog.copy(
                error = "Укажите HTTPS-адрес, логин, пароль и отпечаток сертификата (не короче 16 hex-символов)",
            )
            return
        }
        pcDialog = dialog.copy(busy = true, error = null)
        scope.launch {
            val temp = PcConnection(
                id = "pending",
                name = "Компьютер",
                baseUrl = parsed.baseUrl,
                login = parsed.login,
                password = parsed.password,
                fingerprint = parsed.fingerprint,
                phoneLogin = container.store.phoneLogin,
                phonePassword = container.store.phonePassword,
            )
            try {
                val info = PcLinkClient.hello(temp, container.store.deviceId, container.store.deviceName)
                val all = container.store.pcConnections()
                val existing = all.firstOrNull { info.pcId.isNotBlank() && it.pcId == info.pcId }
                    ?: all.firstOrNull { it.baseUrl == parsed.baseUrl && it.login == parsed.login }
                    ?: all.firstOrNull { it.baseUrl == parsed.baseUrl }
                val connection = if (existing != null) {
                    existing.copy(
                        name = info.pcName,
                        baseUrl = parsed.baseUrl,
                        login = parsed.login,
                        password = parsed.password,
                        fingerprint = parsed.fingerprint,
                        pcId = info.pcId.ifBlank { existing.pcId },
                        phoneLogin = container.store.phoneLogin,
                        phonePassword = container.store.phonePassword,
                    )
                } else {
                    PcConnection(
                        id = UUID.randomUUID().toString(),
                        name = info.pcName,
                        baseUrl = parsed.baseUrl,
                        login = parsed.login,
                        password = parsed.password,
                        fingerprint = parsed.fingerprint,
                        pcId = info.pcId,
                        phoneLogin = container.store.phoneLogin,
                        phonePassword = container.store.phonePassword,
                    )
                }
                if (info.pcId.isNotBlank()) container.uploads.rebind(connection, info.pcId)
                container.pcService.addOrUpdate(connection)
                pcDialog = null
                onOpenPc(connection.id)
            } catch (e: Throwable) {
                val message = (e as? PcLinkException)?.message ?: e.message ?: "Не удалось подключиться к компьютеру"
                pcDialog = dialog.copy(busy = false, error = message)
            }
        }
    }

    fun submitSmb() {
        val dialog = smbDialog ?: return
        if (dialog.busy) return
        val hostRaw = dialog.host.trim()
        val share = dialog.share.trim().trim('/')
        if (hostRaw.isEmpty()) {
            smbDialog = dialog.copy(error = "Укажите сервер: IP-адрес или имя компьютера")
            return
        }
        if (share.isEmpty()) {
            smbDialog = dialog.copy(error = "Укажите сетевую папку (ресурс), например Documents")
            return
        }
        var host = hostRaw
        var port = 445
        val colon = hostRaw.lastIndexOf(':')
        if (colon > 0 && hostRaw.indexOf(':') == colon) {
            val parsedPort = hostRaw.substring(colon + 1).toIntOrNull()
            if (parsedPort != null && parsedPort in 1..65535) {
                host = hostRaw.substring(0, colon)
                port = parsedPort
            }
        }
        val basePath = normalizeBasePath(dialog.basePath)
        val label = dialog.label.trim().ifEmpty {
            "$host/$share" + if (basePath.isNotEmpty()) "/$basePath" else ""
        }
        val connection = SmbConnection(
            id = UUID.randomUUID().toString(),
            label = label,
            host = host,
            share = share,
            basePath = basePath,
            user = dialog.user.trim(),
            password = dialog.password,
            domain = dialog.domain.trim(),
            port = port,
        )
        smbDialog = dialog.copy(busy = true, error = null)
        scope.launch {
            try {
                val session = SmbSession(connection)
                try {
                    session.test()
                } finally {
                    session.close()
                }
                container.store.saveSmb(connection)
                smbList = container.store.smbConnections()
                smbDialog = null
                onOpenSmb(connection.id)
            } catch (e: Throwable) {
                val message = (e as? SmbConnectionException)?.message ?: e.message ?: "Не удалось подключиться к сетевой папке"
                smbDialog = dialog.copy(busy = false, error = message)
            }
        }
    }

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = "Сеть",
                subtitle = "SMB-папки и обмен с Проводником на ПК",
                actions = { TransfersAction() },
            )
        },
        bottomBar = { AppBottomBar("network", onNavigateTab) },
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Компьютеры Проводника")
                    val list = runtimes.values.sortedBy { it.connection.name.lowercase() }
                    if (list.isEmpty()) {
                        Text(
                            "Подключите телефон к Проводнику на компьютере, чтобы передавать файлы через интернет по защищённому каналу.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (runtime in list) {
                        val pc = runtime.connection
                        val status = when {
                            runtime.authError -> "Неверный логин или пароль — подключите заново"
                            runtime.online -> "на связи · ${pc.baseUrl}"
                            else -> "не в сети · ${pc.baseUrl}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPc(pc.id) }
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(Icons.Rounded.Computer, Color(0xFF4C8DFF), size = 42.dp, iconSize = 24.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = runtime.pcName ?: pc.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (runtime.online) {
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF3DAE7C)),
                                        )
                                    }
                                }
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (runtime.authError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (runtime.inbox.isNotEmpty()) {
                                    Text(
                                        text = "Входящие с ПК: ${runtime.inbox.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                val pendingForPc = pendingUploads.count { container.uploads.belongsTo(it, pc) }
                                if (pendingForPc > 0) {
                                    Text(
                                        text = "Ожидают отправки на ПК: $pendingForPc",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                            }
                            IconButton(onClick = { deletePc = pc }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Удалить компьютер",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val knownConnections = runtimes.values.map { it.connection }
                    val orphanUploads = pendingUploads.filter { item ->
                        knownConnections.none { conn -> container.uploads.belongsTo(item, conn) }
                    }
                    if (orphanUploads.isNotEmpty()) {
                        Text(
                            "Очередь отправки на ПК",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        for (item in orphanUploads) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${formatBytes(item.size)} · отправится, когда ПК снова подключат",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { container.uploads.remove(item.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Убрать из очереди")
                                }
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { startDiscovery() }, enabled = !discovering) {
                            if (discovering) {
                                CircularProgressIndicator(
                                    Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (discovering) "Поиск…" else "Найти ПК в сети")
                        }
                        OutlinedButton(onClick = onOpenQr) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("QR-код")
                        }
                        OutlinedButton(onClick = { pcDialog = PcDialogState() }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ввести данные")
                        }
                    }
                    if (discovered.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Найдено в сети",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            for (item in discovered) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconBadge(Icons.Rounded.Wifi, Color(0xFF3DAE7C), size = 36.dp, iconSize = 20.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${item.host}:${item.port}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    FilledTonalButton(onClick = {
                                        pcDialog = PcDialogState(
                                            address = "${item.scheme}://${item.host}:${item.port}/",
                                            fingerprint = item.fingerprint,
                                        )
                                    }) { Text("Подключить") }
                                }
                            }
                        }
                    }
                    Text(
                        "Компьютер и телефон могут быть в разных сетях — главное, чтобы был интернет. На компьютере откройте Проводник → «Обмен с телефоном»: там показаны QR-код, адрес, логин, пароль и отпечаток сертификата. Соединение защищено TLS и проверяется по отпечатку.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Этот телефон: логин ${container.store.phoneLogin} · пароль ${container.store.phonePassword}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Сетевые папки (SMB)")
                    if (smbList.isEmpty()) {
                        Text(
                            "Подключите общую папку Windows-компьютера или NAS по Wi-Fi: файлы будут доступны прямо из проводника.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (conn in smbList) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenSmb(conn.id) }
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(Icons.Rounded.FolderShared, Color(0xFFE8A93A), size = 42.dp, iconSize = 24.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    conn.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    conn.location,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { deleteSmb = conn }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Удалить сетевую папку",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { smbDialog = SmbDialogState() }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Добавить сетевую папку")
                        }
                        OutlinedButton(onClick = { startSmbScan() }, enabled = !scanning) {
                            if (scanning) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (scanning) "Поиск серверов…" else "Найти SMB-серверы")
                        }
                    }
                    if (scanDone) {
                        if (scannedHosts.isEmpty()) {
                            Text(
                                "Серверы с открытым портом 445 не найдены. Проверьте, что на компьютере включён общий доступ к папке, а сеть является частной.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                "Найдены SMB-серверы",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            for (host in scannedHosts) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconBadge(Icons.Rounded.Computer, Color(0xFF4C8DFF), size = 36.dp, iconSize = 20.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(host, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            "SMB · порт 445",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    FilledTonalButton(onClick = { smbDialog = SmbDialogState(host = host) }) {
                                        Text("Подключить")
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Поддерживаются общие папки Windows и NAS (SMB1/SMB2/SMB3). Для гостевого доступа оставьте логин и пароль пустыми. Если папка не открывается, разрешите Проводнику доступ в брандмауэре Windows (порт 445).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    pcDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = { if (!dialog.busy) pcDialog = null },
            title = { Text("Подключение к ПК") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        "Откройте на компьютере «Обмен с телефоном» и отсканируйте QR-код либо введите адрес, логин, пароль и отпечаток оттуда. Можно вставить полную ссылку-приглашение в поле адреса.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = dialog.address,
                        onValueChange = { pcDialog = pcDialog?.copy(address = it, error = null) },
                        label = { Text("Адрес компьютера (HTTPS)") },
                        placeholder = { Text("https://203.0.113.5:38473/") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dialog.login,
                        onValueChange = { pcDialog = pcDialog?.copy(login = it, error = null) },
                        label = { Text("Логин компьютера") },
                        placeholder = { Text("pc-abcdefgh") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dialog.password,
                        onValueChange = { pcDialog = pcDialog?.copy(password = it, error = null) },
                        label = { Text("Пароль компьютера") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dialog.fingerprint,
                        onValueChange = { pcDialog = pcDialog?.copy(fingerprint = it, error = null) },
                        label = { Text("Отпечаток сертификата (SHA-256)") },
                        placeholder = { Text("64 hex-символа") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (dialog.error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            dialog.error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { submitPc() }, enabled = !dialog.busy) {
                    if (dialog.busy) {
                        CircularProgressIndicator(
                            Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (dialog.busy) "Подключение…" else "Подключиться")
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!dialog.busy) pcDialog = null }, enabled = !dialog.busy) {
                    Text("Отмена")
                }
            },
        )
    }

    smbDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = { if (!dialog.busy) smbDialog = null },
            title = { Text("Сетевая папка (SMB)") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        "Укажите компьютер или NAS в вашей сети Wi-Fi и общую папку.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dialog.label,
                        onValueChange = { smbDialog = smbDialog?.copy(label = it, error = null) },
                        label = { Text("Название (необязательно)") },
                        placeholder = { Text("Папка на компьютере") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.host,
                        onValueChange = { smbDialog = smbDialog?.copy(host = it, error = null) },
                        label = { Text("Сервер (IP или имя) *") },
                        placeholder = { Text("192.168.1.10") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.share,
                        onValueChange = { smbDialog = smbDialog?.copy(share = it, error = null) },
                        label = { Text("Сетевая папка (ресурс) *") },
                        placeholder = { Text("Documents") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.basePath,
                        onValueChange = { smbDialog = smbDialog?.copy(basePath = it, error = null) },
                        label = { Text("Папка внутри ресурса (необязательно)") },
                        placeholder = { Text("Отчёты/2026") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.user,
                        onValueChange = { smbDialog = smbDialog?.copy(user = it, error = null) },
                        label = { Text("Пользователь") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.password,
                        onValueChange = { smbDialog = smbDialog?.copy(password = it, error = null) },
                        label = { Text("Пароль") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = dialog.domain,
                        onValueChange = { smbDialog = smbDialog?.copy(domain = it, error = null) },
                        label = { Text("Домен (необязательно)") },
                        singleLine = true,
                        enabled = !dialog.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (dialog.error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            dialog.error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { submitSmb() }, enabled = !dialog.busy) {
                    if (dialog.busy) {
                        CircularProgressIndicator(
                            Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (dialog.busy) "Проверка…" else "Подключиться")
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!dialog.busy) smbDialog = null }, enabled = !dialog.busy) {
                    Text("Отмена")
                }
            },
        )
    }

    deletePc?.let { pc ->
        val pendingForDelete = pendingUploads.count { container.uploads.belongsTo(it, pc) }
        val deleteText = buildString {
            append("Связь с «${pc.name}» будет удалена с телефона. На компьютере ничего не изменится.")
            if (pendingForDelete > 0) {
                append("\n\nВ очереди файлов: $pendingForDelete. Они сохранятся и отправятся после повторного подключения этого ПК.")
            }
        }
        ConfirmDialog(
            title = "Удалить компьютер?",
            text = deleteText,
            confirmText = "Удалить",
            onDismiss = { deletePc = null },
            onConfirm = {
                deletePc = null
                container.pcService.remove(pc.id)
            },
        )
    }
    deleteSmb?.let { conn ->
        ConfirmDialog(
            title = "Удалить сетевую папку?",
            text = "Подключение «${conn.label}» будет удалено с телефона.",
            confirmText = "Удалить",
            onDismiss = { deleteSmb = null },
            onConfirm = {
                deleteSmb = null
                container.store.deleteSmb(conn.id)
                smbList = container.store.smbConnections()
            },
        )
    }
}
