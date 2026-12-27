package com.chinamahjong.app.network

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

object LanNetworkUtils {

    fun getLocalIpv4Candidates(): List<String> {
        val ranked = mutableListOf<Pair<Int, String>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val priority = when {
                    name.startsWith("ap") || name.contains("softap") || name.contains("swlan") -> 0
                    name.startsWith("wlan") -> 1
                    name.startsWith("eth") || name.startsWith("en") -> 2
                    name.contains("rndis") || name.contains("usb") -> 3
                    name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp") -> 9
                    else -> 5
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        ranked.add(priority to ip)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return ranked
            .sortedBy { it.first }
            .map { it.second }
            .distinct()
    }

    fun getBroadcastAddresses(): List<InetAddress> {
        val set = LinkedHashSet<InetAddress>()
        try {
            set.add(InetAddress.getByName("255.255.255.255"))
        } catch (_: Throwable) {
        }
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return set.toList()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                for (ia in iface.interfaceAddresses) {
                    val bcast = ia.broadcast
                    if (bcast is Inet4Address) {
                        set.add(bcast)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return set.toList()
    }

    fun getClientProbeTargets(): List<InetAddress> {
        val set = LinkedHashSet<InetAddress>()
        set.addAll(getBroadcastAddresses())
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return set.toList()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val parts = ip.split('.')
                        if (parts.size == 4 && parts[3] != "1") {
                            try {
                                set.add(InetAddress.getByName("${parts[0]}.${parts[1]}.${parts[2]}.1"))
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return set.toList()
    }
}
