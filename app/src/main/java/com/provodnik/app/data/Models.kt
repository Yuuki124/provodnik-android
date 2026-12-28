package com.provodnik.app.data

enum class FileKind(val label: String) {
    FOLDER("Папка"),
    IMAGE("Изображение"),
    VIDEO("Видео"),
    AUDIO("Аудио"),
    PDF("PDF-документ"),
    DOCUMENT("Документ"),
    TEXT("Текстовый файл"),
    SPREADSHEET("Таблица"),
    PRESENTATION("Презентация"),
    CODE("Код"),
    ARCHIVE("Архив"),
    APK("Приложение"),
    OTHER("Файл"),
}

interface FileItem {
    val name: String
    val isDir: Boolean
    val size: Long
    val lastModified: Long
    val kind: FileKind
}

data class LocalEntry(
    override val name: String,
    val path: String,
    override val isDir: Boolean,
    override val size: Long,
    override val lastModified: Long,
    override val kind: FileKind,
) : FileItem

data class SmbEntry(
    override val name: String,
    val relPath: String,
    override val isDir: Boolean,
    override val size: Long,
    override val lastModified: Long,
    override val kind: FileKind,
) : FileItem

data class RemoteEntry(
    override val name: String,
    val path: String,
    override val isDir: Boolean,
    override val size: Long,
    override val kind: FileKind,
    override val lastModified: Long = 0L,
) : FileItem

enum class CategoryType(val title: String) {
    IMAGES("Изображения"),
    VIDEOS("Видео"),
    AUDIO("Аудио"),
    DOCUMENTS("Документы"),
    DOWNLOADS("Загрузки"),
    APK("APK-файлы"),
    ARCHIVES("Архивы"),
    RECENT("Недавние"),
}

data class StorageRoot(
    val label: String,
    val path: String,
    val removable: Boolean = false,
)

data class StorageBucket(val label: String, val bytes: Long)

data class StorageInfo(
    val root: StorageRoot,
    val totalBytes: Long,
    val freeBytes: Long,
    val buckets: List<StorageBucket>,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}

enum class SortKey(val title: String) {
    NAME("Имя"),
    SIZE("Размер"),
    DATE("Дата"),
    TYPE("Тип"),
}

data class SmbConnection(
    val id: String,
    val label: String,
    val host: String,
    val share: String,
    val basePath: String = "",
    val user: String = "",
    val password: String = "",
    val domain: String = "",
    val port: Int = 445,
) {
    val location: String
        get() {
            val hostPart = if (port != 445) "$host:$port" else host
            val base = basePath.trim('/')
            return buildString {
                append(hostPart).append('/').append(share.trim('/'))
                if (base.isNotEmpty()) append('/').append(base)
            }
        }
}

data class PcConnection(
    val id: String,
    val name: String,
    val baseUrl: String,
    val login: String,
    val password: String,
    val fingerprint: String = "",
    val pcId: String = "",
    // Данные телефона подставляются из ConnectionStore при чтении и в сеть не сохраняются.
    val phoneLogin: String = "",
    val phonePassword: String = "",
)

data class PcDiscoveryResult(
    val name: String,
    val host: String,
    val port: Int,
    val pcId: String = "",
    val scheme: String = "https",
    val fingerprint: String = "",
)

enum class ThemeMode(val title: String) {
    SYSTEM("Как в системе"),
    DARK("Тёмная"),
    LIGHT("Светлая"),
}

enum class StartScreen(val route: String, val title: String) {
    HOME("home", "Главная"),
    FILES("files", "Файлы"),
    NETWORK("network", "Сеть"),
}

data class PcRoot(val name: String, val path: String)

data class PcInfo(
    val pcName: String,
    val receiveDir: String,
    val home: String,
    val roots: List<PcRoot>,
    val pcId: String = "",
)

data class PcList(
    val path: String,
    val parent: String?,
    val entries: List<RemoteEntry>,
)

data class PcInboxItem(
    val id: Long,
    val name: String,
    val size: Long,
)

/** Файл, сохранённый на телефоне и ожидающий отправки на ПК. */
data class PendingUpload(
    val id: String,
    val connectionId: String,
    val dir: String,
    val name: String,
    val size: Long,
    val localPath: String,
    val createdAt: Long,
    val error: String? = null,
    /** Постоянный идентификатор ПК из /api/hello; пуст у записей старой версии. */
    val pcId: String = "",
)

/** Кэш данных ПК для работы без связи: папки, входящие и уже показанные файлы. */
data class PcCache(
    val info: PcInfo? = null,
    val inbox: List<PcInboxItem> = emptyList(),
    val seenInboxIds: Set<Long> = emptySet(),
)

data class PcRuntime(
    val connection: PcConnection,
    val online: Boolean = false,
    val authError: Boolean = false,
    val pcName: String? = null,
    val info: PcInfo? = null,
    val inbox: List<PcInboxItem> = emptyList(),
    val lastSeen: Long = 0L,
)
