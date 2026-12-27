package com.chinamahjong.app.network

import android.content.Context
import android.net.wifi.WifiManager
import com.chinamahjong.app.model.Seat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

class LanDiscovery {

    private var beaconSendJob: Job? = null
    private var beaconListenJob: Job? = null
    private var beaconSocket: DatagramSocket? = null

    private var scanSendJob: Job? = null
    private var scanListenJob: Job? = null
    private var scanSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun startHostBeacon(
        scope: CoroutineScope,
        roomProvider: () -> LanRoomSnapshot?
    ) {
        stopHostBeacon()
        val socket = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1000
                bind(InetSocketAddress(LanProtocol.DISCOVERY_PORT))
            }
        } catch (_: Throwable) {
            try {
                DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 1000
                }
            } catch (_: Throwable) {
                return
            }
        }
        beaconSocket = socket

        beaconSendJob = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val room = roomProvider()
                if (room != null) {
                    sendBeaconToBroadcasts(socket, room)
                }
                delay(1200L)
            }
        }

        beaconListenJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(1024)
            while (isActive && !socket.isClosed) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    socket.receive(pkt)
                    val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                    val parsed = LanProtocol.decodeDiscovery(text)
                    if (parsed is DiscoveryPacket.DiscoverReq) {
                        val room = roomProvider() ?: continue
                        val replyBytes = encodeRoomBeacon(room).toByteArray(Charsets.UTF_8)
                        val reply = DatagramPacket(replyBytes, replyBytes.size, pkt.address, pkt.port)
                        socket.send(reply)
                    }
                } catch (_: SocketTimeoutException) {
                } catch (_: Throwable) {
                    if (socket.isClosed) break
                }
            }
        }
    }

    fun stopHostBeacon() {
        beaconSendJob?.cancel()
        beaconListenJob?.cancel()
        beaconSendJob = null
        beaconListenJob = null
        try {
            beaconSocket?.close()
        } catch (_: Throwable) {
        }
        beaconSocket = null
    }

    fun startClientScan(
        context: Context,
        scope: CoroutineScope,
        onRoomsUpdated: (List<DiscoveredRoom>) -> Unit
    ) {
        stopClientScan()
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("china_mahjong_lan")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }

        val socket = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1000
                bind(InetSocketAddress(LanProtocol.DISCOVERY_PORT))
            }
        } catch (_: Throwable) {
            try {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 1000
                    bind(InetSocketAddress(0))
                }
            } catch (_: Throwable) {
                return
            }
        }
        scanSocket = socket
        val rooms = ConcurrentHashMap<String, DiscoveredRoom>()

        fun emitPruned() {
            val now = System.currentTimeMillis()
            val iter = rooms.entries.iterator()
            while (iter.hasNext()) {
                if (now - iter.next().value.lastSeenMs > 4500L) iter.remove()
            }
            onRoomsUpdated(rooms.values.sortedBy { it.roomName })
        }

        scanSendJob = scope.launch(Dispatchers.IO) {
            val probeBytes = LanProtocol.encodeDiscovery(DiscoveryPacket.DiscoverReq)
                .toByteArray(Charsets.UTF_8)
            while (isActive && !socket.isClosed) {
                for (bcast in LanNetworkUtils.getClientProbeTargets()) {
                    try {
                        socket.send(DatagramPacket(probeBytes, probeBytes.size, bcast, LanProtocol.DISCOVERY_PORT))
                    } catch (_: Throwable) {
                    }
                }
                emitPruned()
                delay(2000L)
            }
        }

        scanListenJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(2048)
            while (isActive && !socket.isClosed) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    socket.receive(pkt)
                    val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                    val parsed = LanProtocol.decodeDiscovery(text)
                    if (parsed is DiscoveryPacket.RoomBeacon) {
                        val senderIp = pkt.address?.hostAddress ?: continue
                        val key = "$senderIp:${parsed.tcpPort}"
                        rooms[key] = DiscoveredRoom(
                            roomName = parsed.roomName.ifBlank { "${parsed.hostName}的房间" },
                            hostName = parsed.hostName,
                            hostIp = senderIp,
                            hostPort = parsed.tcpPort,
                            ruleSetId = parsed.ruleSetId,
                            humanCount = parsed.humanCount,
                            maxPlayers = parsed.maxPlayers,
                            inGame = parsed.inGame,
                            lastSeenMs = System.currentTimeMillis()
                        )
                        emitPruned()
                    }
                } catch (_: SocketTimeoutException) {
                    emitPruned()
                } catch (_: Throwable) {
                    if (socket.isClosed) break
                }
            }
        }
    }

    fun triggerImmediateProbe() {
        val socket = scanSocket ?: return
        if (socket.isClosed) return
        Thread {
            try {
                val probeBytes = LanProtocol.encodeDiscovery(DiscoveryPacket.DiscoverReq)
                    .toByteArray(Charsets.UTF_8)
                for (bcast in LanNetworkUtils.getClientProbeTargets()) {
                    try {
                        socket.send(DatagramPacket(probeBytes, probeBytes.size, bcast, LanProtocol.DISCOVERY_PORT))
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
            }
        }.start()
    }

    fun stopClientScan() {
        scanSendJob?.cancel()
        scanListenJob?.cancel()
        scanSendJob = null
        scanListenJob = null
        try {
            scanSocket?.close()
        } catch (_: Throwable) {
        }
        scanSocket = null
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Throwable) {
        }
        multicastLock = null
    }

    fun releaseAll() {
        stopHostBeacon()
        stopClientScan()
    }

    private fun sendBeaconToBroadcasts(socket: DatagramSocket, room: LanRoomSnapshot) {
        val bytes = encodeRoomBeacon(room).toByteArray(Charsets.UTF_8)
        for (addr in LanNetworkUtils.getBroadcastAddresses()) {
            try {
                socket.send(DatagramPacket(bytes, bytes.size, addr, LanProtocol.DISCOVERY_PORT))
            } catch (_: Throwable) {
            }
        }
    }

    private fun encodeRoomBeacon(room: LanRoomSnapshot): String {
        val hostName = room.slots.firstOrNull { it.seat == Seat.SOUTH }?.nickname ?: "房主"
        return LanProtocol.encodeDiscovery(
            DiscoveryPacket.RoomBeacon(
                roomName = room.roomName,
                hostName = hostName,
                ruleSetId = room.ruleSetId,
                humanCount = room.humanCount,
                maxPlayers = 4,
                tcpPort = room.hostPort,
                inGame = room.inGame
            )
        )
    }
}
