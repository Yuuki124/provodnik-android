package com.provodnik.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.provodnik.app.data.AndroidUpdates
import com.provodnik.app.data.StartScreen
import com.provodnik.app.data.ThemeMode
import com.provodnik.app.ui.components.AppBottomBar
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.ProvodnikTopBar
import com.provodnik.app.ui.components.SectionHeader
import com.provodnik.app.ui.components.TransfersAction

@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun SettingsScreen(
    onNavigateTab: (String) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    startScreen: StartScreen,
    onStartScreenChange: (StartScreen) -> Unit,
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val updateState by container.updates.state.collectAsState()
    val phoneLogin = container.store.phoneLogin
    val phonePassword = container.store.phonePassword

    Scaffold(
        topBar = {
            ProvodnikTopBar(
                title = "Настройки",
                subtitle = "Тема, главный экран и защищённое подключение",
                actions = { TransfersAction() },
            )
        },
        bottomBar = { AppBottomBar("settings", onNavigateTab) },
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "Оформление")
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            for (mode in ThemeMode.values()) {
                                ChoiceRow(
                                    title = mode.title,
                                    selected = themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "Главный экран")
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            for (screen in StartScreen.values()) {
                                ChoiceRow(
                                    title = screen.title,
                                    selected = startScreen == screen,
                                    onClick = { onStartScreenChange(screen) },
                                )
                            }
                        }
                    }
                    Text(
                        "Выбранный раздел будет открываться при следующем запуске Проводника.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "Этот телефон")
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Логин: $phoneLogin",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Пароль: $phonePassword",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Компьютер запоминает логин и пароль телефона при первом безопасном подключении и дальше пускает только этот телефон.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "Подключение к компьютеру")
                    Text(
                        "Компьютер и телефон могут находиться в разных сетях — достаточно интернета. На компьютере откройте Проводник → «Обмен с телефоном» и отсканируйте QR-код либо введите адрес, логин, пароль и отпечаток сертификата на вкладке «Сеть».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "Обновления")
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Установленная версия: ${updateState.currentVersion}",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (updateState.checking) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    "Проверка обновлений на GitHub…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val info = updateState.info
                            if (info != null) {
                                val published = AndroidUpdates.formatDate(info.publishedAt)
                                Text(
                                    text = if (updateState.updateAvailable) {
                                        "Доступно обновление ${info.version}"
                                    } else {
                                        "Последний релиз на GitHub: ${info.version}" +
                                            if (published != null) " от $published" else ""
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (updateState.updateAvailable) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    "Описание изменений:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    AndroidUpdates.cleanNotes(info.notes),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (updateState.error != null) {
                                Text(
                                    updateState.error.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (updateState.downloading) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                val progress = updateState.downloadProgress
                                Text(
                                    if (progress >= 0) "Загрузка APK: $progress%" else "Загрузка APK…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (updateState.downloadError != null) {
                                Text(
                                    updateState.downloadError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { container.updates.check() },
                                    enabled = !updateState.checking && !updateState.downloading,
                                ) {
                                    Text(if (updateState.checked) "Проверить снова" else "Проверить обновления")
                                }
                                if (updateState.updateAvailable && info?.apkUrl != null) {
                                    Button(
                                        onClick = { container.updates.downloadAndInstall() },
                                        enabled = !updateState.downloading && !updateState.checking,
                                    ) {
                                        Text(if (updateState.downloading) "Загрузка…" else "Скачать и установить")
                                    }
                                }
                            }
                            if (info != null) {
                                Text(
                                    "Ссылка на релиз: ${info.pageUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    AndroidUpdates.openUrl(
                                        context,
                                        info?.pageUrl ?: AndroidUpdates.REPO_URL + "/releases",
                                    )
                                },
                            ) {
                                Text("Открыть релизы на GitHub")
                            }
                            Text(
                                "Приложение само проверит наличие обновления при запуске; здесь можно проверить вручную, прочитать список изменений и скачать APK.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeader(title = "О приложении")
                    Text(
                        "Проводник для Android · версия ${updateState.currentVersion}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
