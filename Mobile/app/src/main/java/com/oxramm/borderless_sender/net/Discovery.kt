package com.oxramm.borderless_sender.net

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.nio.charset.StandardCharsets

data class DiscoveredHost(val ip: String, val name: String)

private const val DISCOVERY_PORT = 53422
private const val DISCOVER_MESSAGE = "BORDERLESS_DISCOVER"
private const val RESPONSE_PREFIX = "BORDERLESS_HERE"
private const val SCAN_TIMEOUT_MS = 1500

/**
 * Broadcasts a discovery probe on the LAN and collects replies from any running Borderless
 * Receiver. Blocking (uses a socket receive timeout loop) - must be called from a background
 * thread, never the main thread.
 */
object Discovery {
    fun scan(): List<DiscoveredHost> {
        val results = mutableMapOf<String, DiscoveredHost>()
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = SCAN_TIMEOUT_MS
            val message = DISCOVER_MESSAGE.toByteArray(StandardCharsets.UTF_8)
            for (broadcastAddress in broadcastAddresses()) {
                runCatching {
                    socket.send(DatagramPacket(message, message.size, broadcastAddress, DISCOVERY_PORT))
                }
            }

            val buffer = ByteArray(512)
            val deadline = System.currentTimeMillis() + SCAN_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                    val parts = text.split("|")
                    if (parts.size == 3 && parts[0] == RESPONSE_PREFIX) {
                        val ip = packet.address.hostAddress ?: continue
                        results[ip] = DiscoveredHost(ip, parts[1])
                    }
                } catch (e: Exception) {
                    break // socket timeout (scan window elapsed) or closed
                }
            }
        }
        return results.values.toList()
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val addresses = mutableListOf<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    addr.broadcast?.let { addresses.add(it) }
                }
            }
        }
        if (addresses.isEmpty()) {
            runCatching { addresses.add(InetAddress.getByName("255.255.255.255")) }
        }
        return addresses
    }
}
