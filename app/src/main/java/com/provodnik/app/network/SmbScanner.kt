package com.provodnik.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * Быстрый поиск SMB-серверов в локальной сети: проверяем доступность TCP-порта 445
 * у адресов из подсети телефона (не более 254 адресов на интерфейс).
 */
object SmbScanner {
    suspend fun scanLocalNetwork(timeoutMs: Int = 350): List<String> = withContext(Dispatchers.IO) {
        val targets = targetAddresses()
        if (targets.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(48)
        coroutineScope {
            targets.map { ip ->
                async {
                    semaphore.withPermit {
                        if (portOpen(ip, 445, timeoutMs)) ip else null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun portOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun targetAddresses(): List<String> {
        val result = LinkedHashSet<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val wifi = interfaces.filter {
                it.isUp && !it.isLoopback && (
                    it.name.startsWith("wlan") || it.name.startsWith("wifi") ||
                        it.name.startsWith("eth") || it.name.startsWith("ap")
                    )
            }
            val chosen = wifi.ifEmpty {
                interfaces.filter {
                    it.isUp && !it.isLoopback &&
                        !it.name.startsWith("rmnet") && !it.name.startsWith("tun") && !it.name.startsWith("ppp")
                }
            }
            for (nif in chosen) {
                for (interfaceAddress in nif.interfaceAddresses) {
                    val address = interfaceAddress.address as? Inet4Address ?: continue
                    if (address.isLoopbackAddress || address.isLinkLocalAddress) continue
                    val host = address.hostAddress ?: continue
                    val ipInt = ipToInt(host)
                    val networkStart = ipInt and 0xFFFFFF00.toInt()
                    val networkEnd = networkStart or 0xFF
                    for (candidate in networkStart..networkEnd) {
                        if (candidate != ipInt) result += intToIp(candidate)
                    }
                }
            }
        }
        return result.take(254)
    }

    private fun ipToInt(host: String): Int {
        val bytes = InetAddress.getByName(host).address
        return ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
    }

    private fun intToIp(value: Int): String =
        "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"
}
