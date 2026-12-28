package com.provodnik.app.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ConnectionStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("provodnik_prefs", Context.MODE_PRIVATE)

    val deviceId: String
        get() {
            // ANDROID_ID не меняется при переустановке приложения (в рамках пользователя и подписи),
            // поэтому очередь на ПК, адресованная этому устройству, не теряется.
            val androidId = runCatching {
                Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
            }.getOrNull()?.trim()
            if (!androidId.isNullOrBlank() &&
                androidId.length in 8..64 &&
                androidId.all { it.isLetterOrDigit() }
            ) {
                return androidId
            }
            val existing = prefs.getString("device_id", null)
            if (!existing.isNullOrBlank()) return existing
            val id = UUID.randomUUID().toString().replace("-", "").take(16)
            prefs.edit().putString("device_id", id).apply()
            return id
        }

    var deviceName: String
        get() = prefs.getString("device_name", null)?.takeIf { it.isNotBlank() }
            ?: Build.MODEL?.takeIf { it.isNotBlank() } ?: "Телефон"
        set(value) {
            val clean = value.trim().take(64).ifEmpty { "Телефон" }
            prefs.edit().putString("device_name", clean).apply()
        }

    var localSort: SortKey
        get() = runCatching { SortKey.valueOf(prefs.getString("local_sort", null) ?: "NAME") }.getOrDefault(SortKey.NAME)
        set(value) = prefs.edit().putString("local_sort", value.name).apply()

    var localSortAsc: Boolean
        get() = prefs.getBoolean("local_sort_asc", true)
        set(value) = prefs.edit().putBoolean("local_sort_asc", value).apply()

    var localGrid: Boolean
        get() = prefs.getBoolean("local_grid", false)
        set(value) = prefs.edit().putBoolean("local_grid", value).apply()

    var showHidden: Boolean
        get() = prefs.getBoolean("show_hidden", false)
        set(value) = prefs.edit().putBoolean("show_hidden", value).apply()

    // ---------- Оформление и главный экран ----------

    var themeMode: ThemeMode
        get() = runCatching {
            ThemeMode.valueOf(prefs.getString("theme_mode", null) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        set(value) = prefs.edit().putString("theme_mode", value.name).apply()

    var startScreen: StartScreen
        get() = runCatching {
            StartScreen.valueOf(prefs.getString("start_screen", null) ?: StartScreen.HOME.name)
        }.getOrDefault(StartScreen.HOME)
        set(value) = prefs.edit().putString("start_screen", value.name).apply()

    // ---------- Логин и пароль этого телефона ----------

    val phoneLogin: String
        get() {
            val existing = prefs.getString("phone_login", null)
            if (!existing.isNullOrBlank()) return existing
            val generated = "ph-" + randomToken(8, "abcdefghijkmnopqrstuvwxyz23456789")
            prefs.edit().putString("phone_login", generated).apply()
            return generated
        }

    val phonePassword: String
        get() {
            val existing = prefs.getString("phone_password", null)
            if (!existing.isNullOrBlank()) return existing
            val generated = randomToken(16, "ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
            prefs.edit().putString("phone_password", generated).apply()
            return generated
        }

    private fun randomToken(length: Int, alphabet: String): String {
        val random = java.security.SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    // ---------- SMB ----------

    fun smbConnections(): List<SmbConnection> {
        val raw = prefs.getString("smb_connections", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").ifBlank { return@mapNotNull null }
                val host = obj.optString("host").ifBlank { return@mapNotNull null }
                val share = obj.optString("share").ifBlank { return@mapNotNull null }
                SmbConnection(
                    id = id,
                    label = obj.optString("label").ifBlank { "$host/$share" },
                    host = host,
                    share = share,
                    basePath = normalizeBasePath(obj.optString("basePath")),
                    user = obj.optString("user"),
                    password = obj.optString("password"),
                    domain = obj.optString("domain"),
                    port = obj.optInt("port", 445).let { if (it in 1..65535) it else 445 },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveSmb(connection: SmbConnection) {
        writeSmb(smbConnections().filterNot { it.id == connection.id } + connection)
    }

    fun deleteSmb(id: String) {
        writeSmb(smbConnections().filterNot { it.id == id })
    }

    private fun writeSmb(list: List<SmbConnection>) {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("host", item.host)
                    .put("share", item.share)
                    .put("basePath", item.basePath)
                    .put("user", item.user)
                    .put("password", item.password)
                    .put("domain", item.domain)
                    .put("port", item.port),
            )
        }
        prefs.edit().putString("smb_connections", array.toString()).apply()
    }

    // ---------- Проводник на ПК ----------

    fun pcConnections(): List<PcConnection> {
        val raw = prefs.getString("pc_connections", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").ifBlank { return@mapNotNull null }
                val baseUrl = obj.optString("baseUrl").ifBlank { return@mapNotNull null }
                val login = obj.optString("login").ifBlank { return@mapNotNull null }
                val password = obj.optString("password").ifBlank { return@mapNotNull null }
                PcConnection(
                    id = id,
                    name = obj.optString("name").ifBlank { "Компьютер" },
                    baseUrl = baseUrl,
                    login = login,
                    password = password,
                    fingerprint = obj.optString("fingerprint"),
                    pcId = obj.optString("pc_id"),
                    phoneLogin = phoneLogin,
                    phonePassword = phonePassword,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun pcConnection(id: String): PcConnection? = pcConnections().firstOrNull { it.id == id }

    fun savePc(connection: PcConnection) {
        writePc(pcConnections().filterNot { it.id == connection.id } + connection)
    }

    fun deletePc(id: String) {
        writePc(pcConnections().filterNot { it.id == id })
        prefs.edit().remove("pc_cache_$id").apply()
    }

    // ---------- Кэш данных ПК для работы без связи ----------

    fun pcCache(id: String): PcCache {
        val raw = prefs.getString("pc_cache_$id", null) ?: return PcCache()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return PcCache()
        var info: PcInfo? = null
        obj.optJSONObject("info")?.let { infoObj ->
            val roots = ArrayList<PcRoot>()
            infoObj.optJSONArray("roots")?.let { array ->
                for (i in 0 until array.length()) {
                    val root = array.optJSONObject(i) ?: continue
                    val path = root.optString("path")
                    if (path.isNotBlank()) {
                        roots += PcRoot(root.optString("name").ifBlank { path }, path)
                    }
                }
            }
            info = PcInfo(
                pcName = infoObj.optString("pcName").ifBlank { "Компьютер" },
                receiveDir = infoObj.optString("receiveDir"),
                home = infoObj.optString("home"),
                roots = roots,
            )
        }
        val inbox = ArrayList<PcInboxItem>()
        obj.optJSONArray("inbox")?.let { array ->
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isNotBlank()) {
                    inbox += PcInboxItem(item.optLong("id"), name, item.optLong("size"))
                }
            }
        }
        val seen = HashSet<Long>()
        obj.optJSONArray("seenInboxIds")?.let { array ->
            for (i in 0 until array.length()) seen += array.optLong(i)
        }
        return PcCache(info = info, inbox = inbox, seenInboxIds = seen)
    }

    fun savePcInfo(id: String, info: PcInfo) {
        writePcCache(id, pcCache(id).copy(info = info))
    }

    fun savePcInbox(id: String, inbox: List<PcInboxItem>) {
        writePcCache(id, pcCache(id).copy(inbox = inbox))
    }

    fun savePcSeenInboxIds(id: String, ids: Set<Long>) {
        writePcCache(id, pcCache(id).copy(seenInboxIds = ids))
    }

    private fun writePcCache(id: String, cache: PcCache) {
        val obj = JSONObject()
        cache.info?.let { info ->
            val roots = JSONArray()
            for (root in info.roots) {
                roots.put(JSONObject().put("name", root.name).put("path", root.path))
            }
            obj.put(
                "info",
                JSONObject()
                    .put("pcName", info.pcName)
                    .put("receiveDir", info.receiveDir)
                    .put("home", info.home)
                    .put("roots", roots),
            )
        }
        val inbox = JSONArray()
        for (item in cache.inbox) {
            inbox.put(JSONObject().put("id", item.id).put("name", item.name).put("size", item.size))
        }
        obj.put("inbox", inbox)
        val seen = JSONArray()
        for (itemId in cache.seenInboxIds) seen.put(itemId)
        obj.put("seenInboxIds", seen)
        prefs.edit().putString("pc_cache_$id", obj.toString()).apply()
    }

    private fun writePc(list: List<PcConnection>) {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("baseUrl", item.baseUrl)
                    .put("login", item.login)
                    .put("password", item.password)
                    .put("fingerprint", item.fingerprint)
                    .put("pc_id", item.pcId),
            )
        }
        prefs.edit().putString("pc_connections", array.toString()).apply()
    }
}
