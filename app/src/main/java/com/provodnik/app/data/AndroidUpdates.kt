package com.provodnik.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AndroidUpdateInfo(
    val version: String,
    val tag: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val publishedAt: String,
    val apkUrl: String?,
)

data class AndroidUpdateState(
    val checking: Boolean = false,
    val checked: Boolean = false,
    val currentVersion: String = "",
    val info: AndroidUpdateInfo? = null,
    val updateAvailable: Boolean = false,
    val error: String? = null,
    val downloading: Boolean = false,
    val downloadProgress: Int = -1,
    val downloadError: String? = null,
)

object AndroidUpdates {
    const val REPO_URL = "https://github.com/Yuuki124/provodnik-android"
    const val RELEASES_API =
        "https://api.github.com/repos/Yuuki124/provodnik-android/releases?per_page=10"
    private const val DOWNLOAD_PREFIX =
        "https://github.com/Yuuki124/provodnik-android/releases/download/"

    @Suppress("DEPRECATION")
    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "0.0.0"

    fun isNewer(current: String, candidate: String): Boolean {
        fun parts(version: String): List<Long> = version
            .trim()
            .trimStart('v', 'V')
            .split('.')
            .map { part ->
                part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L
            }

        val a = parts(current)
        val b = parts(candidate)
        val length = maxOf(a.size, b.size)
        for (index in 0 until length) {
            val left = a.getOrElse(index) { 0L }
            val right = b.getOrElse(index) { 0L }
            if (left != right) return right > left
        }
        return false
    }

    fun cleanNotes(notes: String): String {
        val lines = notes.lines().map { raw ->
            var line = raw.trim().replace("**", "").replace("`", "")
            if (line.startsWith("- ")) line = "• ${line.substring(2)}"
            line.trimEnd()
        }.toMutableList()
        while (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
        while (lines.lastOrNull()?.isBlank() == true) lines.removeAt(lines.lastIndex)
        return if (lines.isEmpty()) {
            "Описание изменений не указано."
        } else {
            lines.joinToString("\n")
        }
    }

    fun formatDate(iso: String): String? {
        if (iso.length < 10) return null
        val year = iso.substring(0, 4)
        val month = iso.substring(5, 7)
        val day = iso.substring(8, 10)
        if (!year.all { it.isDigit() } || !month.all { it.isDigit() } || !day.all { it.isDigit() }) {
            return null
        }
        return "$day.$month.$year"
    }

    fun parseLatestRelease(text: String): AndroidUpdateInfo {
        val releases = JSONArray(text)
        var release: JSONObject? = null
        for (index in 0 until releases.length()) {
            val item = releases.optJSONObject(index) ?: continue
            if (item.optBoolean("draft", false) || item.optBoolean("prerelease", false)) continue
            release = item
            break
        }
        val selected = release ?: throw IllegalStateException(
            "В репозитории пока нет опубликованных релизов",
        )
        val tag = selected.optString("tag_name").trim()
        if (tag.isEmpty()) throw IllegalStateException("В релизе GitHub не указана версия")
        val version = tag.trimStart('v', 'V')
        val title = selected.optString("name").trim().ifEmpty { tag }
        val notes = selected.optString("body", "")
        val pageUrl = selected.optString("html_url").trim().ifEmpty { "$REPO_URL/releases/tag/$tag" }
        val publishedAt = selected.optString("published_at", "")
        var apkUrl: String? = null
        selected.optJSONArray("assets")?.let { assets ->
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.lowercase().startsWith("provodnik-android-") &&
                    name.lowercase().endsWith(".apk") &&
                    url.startsWith(DOWNLOAD_PREFIX)
                ) {
                    apkUrl = url
                    break
                }
            }
        }
        return AndroidUpdateInfo(
            version = version,
            tag = tag,
            title = title,
            notes = notes,
            pageUrl = pageUrl,
            publishedAt = publishedAt,
            apkUrl = apkUrl,
        )
    }

    fun fetchLatest(): AndroidUpdateInfo {
        val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            useCaches = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Provodnik-Android")
        }
        try {
            val status = connection.responseCode
            if (status == 403 || status == 429) {
                throw IllegalStateException("GitHub временно ограничил частоту запросов. Попробуйте позже")
            }
            if (status !in 200..299) {
                throw IllegalStateException("GitHub ответил ошибкой HTTP $status")
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseLatestRelease(text)
        } catch (error: IllegalStateException) {
            throw error
        } catch (error: Throwable) {
            throw IllegalStateException("Не удалось связаться с GitHub: ${error.message ?: "ошибка сети"}")
        } finally {
            connection.disconnect()
        }
    }

    fun downloadApk(
        context: Context,
        info: AndroidUpdateInfo,
        onProgress: (Long, Long) -> Unit,
    ): File {
        val urlText = info.apkUrl
            ?: throw IllegalStateException("В релизе нет APK-файла обновления")
        if (!urlText.startsWith(DOWNLOAD_PREFIX)) {
            throw IllegalStateException("Ссылка на обновление не относится к репозиторию Проводника")
        }
        val fileName = urlText.substringAfterLast('/')
        if (fileName.isEmpty() || !fileName.lowercase().endsWith(".apk") ||
            fileName.contains("..") || fileName.contains('/') || fileName.contains('\\')
        ) {
            throw IllegalStateException("Некорректное имя файла обновления")
        }
        val safeVersion = info.version.filter { it.isLetterOrDigit() || it in ".-_" }
            .ifEmpty { "update" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "Provodnik-Android-$safeVersion.apk")
        val part = File(dir, "Provodnik-Android-$safeVersion.apk.part")
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 60000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Provodnik-Android")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Не удалось скачать обновление (код $status)")
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: -1L
            var done = 0L
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(done, total)
                    }
                    output.flush()
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            return target
        } catch (error: IllegalStateException) {
            part.delete()
            throw error
        } catch (error: Throwable) {
            part.delete()
            throw IllegalStateException("Ошибка загрузки обновления: ${error.message ?: "ошибка сети"}")
        } finally {
            connection.disconnect()
        }
    }

    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

class AppUpdates(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(
        AndroidUpdateState(currentVersion = AndroidUpdates.currentVersion(context)),
    )
    val state: StateFlow<AndroidUpdateState> = _state.asStateFlow()

    fun check() {
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, error = null, downloadError = null) }
        scope.launch {
            val current = AndroidUpdates.currentVersion(context)
            val result = withContext(Dispatchers.IO) {
                runCatching { AndroidUpdates.fetchLatest() }
            }
            _state.update { state ->
                result.fold(
                    onSuccess = { info ->
                        state.copy(
                            checking = false,
                            checked = true,
                            currentVersion = current,
                            info = info,
                            updateAvailable = AndroidUpdates.isNewer(current, info.version),
                            error = null,
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            checking = false,
                            checked = true,
                            currentVersion = current,
                            error = error.message ?: "Не удалось проверить обновления",
                        )
                    },
                )
            }
        }
    }

    fun downloadAndInstall() {
        val snapshot = _state.value
        val info = snapshot.info ?: return
        if (!snapshot.updateAvailable || snapshot.downloading) return
        _state.update { it.copy(downloading = true, downloadProgress = -1, downloadError = null) }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    AndroidUpdates.downloadApk(context, info) { done, total ->
                        val percent = if (total > 0) {
                            ((done * 100L) / total).toInt().coerceIn(0, 100)
                        } else {
                            -1
                        }
                        _state.update { it.copy(downloadProgress = percent) }
                    }
                }
            }
            result.fold(
                onSuccess = { file ->
                    val install = withContext(Dispatchers.Main) {
                        runCatching { AndroidUpdates.installApk(context, file) }
                    }
                    _state.update {
                        it.copy(
                            downloading = false,
                            downloadProgress = -1,
                            downloadError = install.exceptionOrNull()?.let { err ->
                                "Не удалось открыть установщик: ${err.message ?: "ошибка"}"
                            },
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            downloading = false,
                            downloadProgress = -1,
                            downloadError = error.message ?: "Не удалось скачать обновление",
                        )
                    }
                },
            )
        }
    }
}
