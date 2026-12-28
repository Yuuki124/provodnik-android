package com.provodnik.app.network

import com.provodnik.app.data.PcDiscoveryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/**
 * Поиск запущенных Проводников в локальной сети по UDP-broadcast.
 * Десктопный Проводник отвечает unicast-пакетом с именем компьютера и портом HTTP-сервера.
 */
object PcDiscovery {
    const val PORT = 38474
    private const val REQUEST = "{\"app\":\"provodnik\",\"type\":\"discover\",\"v\":1}"

    suspend fun discover(timeoutMs: Long = 2600): List<PcDiscoveryResult> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, PcDiscoveryResult>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            socket.broadcast = true
            val payload = REQUEST.toByteArray(Charsets.UTF_8)
            for (target in broadcastTargets()) {
                runCatching {
                    socket.send(DatagramPacket(payload, payload.size, target, PORT))
                }
            }
            val started = System.currentTimeMillis()
            var lastReply = 0L
            val buffer = ByteArray(4096)
            while (true) {
                val now = System.currentTimeMillis()
                if (now - started >= timeoutMs) break
                if (found.isNotEmpty() && now - lastReply > 550L) break
                socket.soTimeout = 200
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                val host = packet.address?.hostAddress ?: continue
                val result = parseOffer(text, host) ?: continue
                found["${result.host}:${result.port}"] = result
                lastReply = System.currentTimeMillis()
            }
        } catch (_: Throwable) {
            // Сеть недоступна — возвращаем то, что успели найти.
        } finally {
            runCatching { socket?.close() }
        }
        found.values.toList()
    }

    internal fun parseOffer(text: String, host: String): PcDiscoveryResult? {
        return runCatching {
            val json = JSONObject(text)
            if (json.optString("app") != "provodnik") return null
            if (json.optString("type") != "offer") return null
            val port = json.optInt("http_port", 0)
            if (port !in 1..65535) return null
            PcDiscoveryResult(
                name = json.optString("pc_name").ifBlank { "Компьютер" },
                host = host,
                port = port,
                pcId = json.optString("pc_id"),
                scheme = json.optString("scheme").ifBlank { "https" },
                fingerprint = PcLinkParser.normalizeFingerprint(json.optString("fp")),
            )
        }.getOrNull()
    }

    private fun broadcastTargets(): List<InetAddress> {
        val targets = LinkedHashSet<InetAddress>()
        runCatching { targets += InetAddress.getByName("255.255.255.255") }
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (nif in interfaces.toList()) {
                if (!nif.isUp || nif.isLoopback) continue
                for (address in nif.interfaceAddresses) {
                    val broadcast = address.broadcast
                    if (broadcast is Inet4Address) targets += broadcast
                }
            }
        }
        return targets.toList()
    }
}
