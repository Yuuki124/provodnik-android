package com.provodnik.app.data

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ConnectionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("provodnik_prefs", Context.MODE_PRIVATE)

    val deviceId: String
        get() {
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
                val token = obj.optString("token").ifBlank { return@mapNotNull null }
                PcConnection(
                    id = id,
                    name = obj.optString("name").ifBlank { "Компьютер" },
                    baseUrl = baseUrl,
                    token = token,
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
    }

    private fun writePc(list: List<PcConnection>) {
        val array = JSONArray()
        for (item in list) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("baseUrl", item.baseUrl)
                    .put("token", item.token),
            )
        }
        prefs.edit().putString("pc_connections", array.toString()).apply()
    }
}
