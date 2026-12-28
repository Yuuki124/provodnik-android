package com.provodnik.app.network

import java.net.URI
import java.net.URLDecoder

/**
 * Разбор защищённых ссылок-приглашений и QR-кодов десктопного Проводника.
 * Ссылка имеет вид: https://host:port/?login=...&password=...&fp=<sha256 сертификата>.
 * Чистые функции без зависимостей от Android — покрыты JVM-тестами.
 */
object PcLinkParser {
    data class Parsed(
        val baseUrl: String,
        val login: String,
        val password: String,
        val fingerprint: String,
    )

    const val DEFAULT_PORT = 38473

    fun normalizeFingerprint(input: String): String =
        input.trim().lowercase().filter { it in '0'..'9' || it in 'a'..'f' }

    fun parseQr(raw: String): Parsed? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port in 1..65535) uri.port else 443
        val query = uri.rawQuery ?: return null
        val values = HashMap<String, String>()
        for (part in query.split('&')) {
            val index = part.indexOf('=')
            if (index <= 0) continue
            val key = part.substring(0, index).lowercase()
            val value = runCatching {
                URLDecoder.decode(part.substring(index + 1), "UTF-8")
            }.getOrNull() ?: continue
            values[key] = value.trim()
        }
        val login = values["login"].orEmpty()
        val password = values["password"].orEmpty()
        val fingerprint = normalizeFingerprint(values["fp"].orEmpty())
        if (login.isEmpty() || password.isEmpty() || fingerprint.length < 16) return null
        return Parsed(
            baseUrl = "https://$host:$port/",
            login = login,
            password = password,
            fingerprint = fingerprint,
        )
    }

    fun normalizeBaseUrl(input: String): String? {
        var text = input.trim()
        if (text.isEmpty()) return null
        if (!text.contains("://")) text = "https://$text"
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port in 1..65535) uri.port else DEFAULT_PORT
        return "https://$host:$port/"
    }

    /**
     * Превращает введённые пользователем данные в параметры подключения.
     * Если в поле адреса вставлена полная ссылка-приглашение, она разбирается как QR-код.
     */
    fun fromManualInput(
        address: String,
        login: String,
        password: String,
        fingerprint: String,
    ): Parsed? {
        val trimmedAddress = address.trim()
        if (trimmedAddress.contains("login=", ignoreCase = true)) {
            val parsed = parseQr(trimmedAddress)
            if (parsed != null) return parsed
        }
        val base = normalizeBaseUrl(trimmedAddress) ?: return null
        val cleanLogin = login.trim()
        val cleanPassword = password.trim()
        val cleanFingerprint = normalizeFingerprint(fingerprint)
        if (cleanLogin.isEmpty() || cleanPassword.isEmpty()) return null
        if (cleanFingerprint.length !in 16..64) return null
        return Parsed(base, cleanLogin, cleanPassword, cleanFingerprint)
    }
}
