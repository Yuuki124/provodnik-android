package com.provodnik.app.network

import java.net.URI
import java.net.URLDecoder

/**
 * Разбор адресов и QR-кодов, которые показывает десктопный Проводник.
 * Чистые функции без зависимостей от Android — покрыты JVM-тестами.
 */
object PcLinkParser {
    data class Parsed(val baseUrl: String, val token: String)

    const val DEFAULT_PORT = 38473

    fun parseQr(raw: String): Parsed? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port in 1..65535) uri.port else if (scheme == "https") 443 else 80
        val query = uri.rawQuery ?: return null
        val token = query.split('&').mapNotNull { part ->
            val index = part.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val key = part.substring(0, index)
            if (!key.equals("token", ignoreCase = true)) return@mapNotNull null
            val value = runCatching { URLDecoder.decode(part.substring(index + 1), "UTF-8") }.getOrNull()
            value?.trim()?.takeIf { it.isNotEmpty() }
        }.firstOrNull() ?: return null
        return Parsed("$scheme://$host:$port/", token)
    }

    fun normalizeBaseUrl(input: String): String? {
        var text = input.trim()
        if (text.isEmpty()) return null
        if (!text.contains("://")) text = "http://$text"
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port in 1..65535) uri.port else if (scheme == "https") 443 else DEFAULT_PORT
        return "$scheme://$host:$port/"
    }

    /**
     * Превращает введённые пользователем адрес и код в параметры подключения.
     * Если в адрес вставлена полная ссылка с token=..., она разбирается как QR-код.
     */
    fun fromManualInput(address: String, token: String): Parsed? {
        val trimmedAddress = address.trim()
        val trimmedToken = token.trim()
        if (trimmedAddress.contains("token=", ignoreCase = true)) {
            val parsed = parseQr(trimmedAddress)
            if (parsed != null) return parsed
        }
        val base = normalizeBaseUrl(trimmedAddress) ?: return null
        if (trimmedToken.isEmpty()) return null
        return Parsed(base, trimmedToken)
    }
}
