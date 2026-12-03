package com.nova.browser.remote

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** The TV's address on the home network, for the QR link a phone can reach. */
object LanAddress {

    /**
     * The first site-local IPv4 on an up, non-loopback interface. Wi-Fi and Ethernet are
     * preferred over virtual interfaces (VPNs, mobile hotspots expose site-local addresses
     * too, but a phone on the same LAN cannot reach those). Null when nothing is connected.
     */
    fun ipv4(): String? {
        val interfaces = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        } catch (e: Exception) {
            return null
        }
        val addresses = interfaces
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { iface ->
                runCatching { iface.inetAddresses.toList() }.getOrDefault(emptyList())
            }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
        return (addresses.firstOrNull { it.isPreferredInterface() } ?: addresses.firstOrNull())?.hostAddress
    }

    private fun InetAddress.isPreferredInterface(): Boolean {
        val name = runCatching { NetworkInterface.getByInetAddress(this)?.name }
            .getOrNull()?.lowercase() ?: return false
        return name.startsWith("wlan") || name.startsWith("eth")
    }
}
