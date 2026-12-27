package com.chinamahjong.app.network

import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class LanHostServer(
    private val scope: CoroutineScope,
    private val roomName: String,
    private val hostNickname: String,
    private val ruleSetId: RuleSetId,
    private val baseStakeMultiplier: Int,
    private val aiDifficulty: AiDifficulty,
    private val hostIp: String,
    private val port: Int = LanProtocol.DEFAULT_TCP_PORT,
    private val onRoomChanged: (LanRoomSnapshot) -> Unit,
    private val onClientMessage: (Seat, LanMessage) -> Unit,
    private val onClientDisconnected: (Seat, String) -> Unit
) {
    private class ClientConn(
        val seat: Seat,
        val nickname: String,
        val socket: Socket,
        val writer: BufferedWriter
    ) {
        val sendLock = Any()
        fun send(line: String): Boolean = try {
            synchronized(sendLock) {
                writer.write(line)
                writer.newLine()
                writer.flush()
            }
            true
        } catch (_: Throwable) {
            false
        }
        fun close() {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    private val seatLock = Any()
    private val clients = ConcurrentHashMap<Seat, ClientConn>()
    private val seatOrder = listOf(Seat.EAST, Seat.NORTH, Seat.WEST)
    private val aiDefaultNames = mapOf(
        Seat.EAST to "东家·青竹",
        Seat.NORTH to "北家·云鹤",
        Seat.WEST to "西家·玉兰"
    )

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var boundPort: Int = port
        private set

    @Volatile
    var inGame: Boolean = false
        private set

    fun start(): Result<Int> {
        return try {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port))
            }
            serverSocket = ss
            boundPort = ss.localPort
            onRoomChanged(buildSnapshot())

            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !ss.isClosed) {
                    val socket = try {
                        ss.accept()
                    } catch (_: Throwable) {
                        break
                    }
                    launch(Dispatchers.IO) { handleIncomingSocket(socket) }
                }
            }
            Result.success(boundPort)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun setInGame(active: Boolean) {
        inGame = active
        val snap = buildSnapshot()
        onRoomChanged(snap)
        broadcastRaw(LanProtocol.encode(LanMessage.RoomUpdate(snap)))
    }

    fun buildSnapshot(): LanRoomSnapshot {
        val slots = Seat.entries.map { seat ->
            if (seat == Seat.SOUTH) {
                LanSeatSlot(
                    seat = seat,
                    nickname = hostNickname,
                    isHuman = true,
                    isHost = true,
                    isConnected = true
                )
            } else {
                val c = clients[seat]
                if (c != null) {
                    LanSeatSlot(
                        seat = seat,
                        nickname = c.nickname,
                        isHuman = true,
                        isHost = false,
                        isConnected = true
                    )
                } else {
                    LanSeatSlot(
                        seat = seat,
                        nickname = aiDefaultNames.getValue(seat),
                        isHuman = false,
                        isHost = false,
                        isConnected = false
                    )
                }
            }
        }
        return LanRoomSnapshot(
            roomName = roomName,
            ruleSetId = ruleSetId,
            baseStakeMultiplier = baseStakeMultiplier,
            aiDifficulty = aiDifficulty,
            hostIp = hostIp,
            hostPort = boundPort,
            inGame = inGame,
            slots = slots
        )
    }

    fun connectedHumanSeats(): Set<Seat> = buildSet {
        add(Seat.SOUTH)
        addAll(clients.keys)
    }

    fun customNames(): Map<Seat, String> {
        val map = mutableMapOf(Seat.SOUTH to hostNickname)
        for ((seat, conn) in clients) {
            map[seat] = conn.nickname
        }
        return map
    }

    fun broadcastGameState(
        state: GameTableState,
        bannerSeat: Seat? = null,
        bannerText: String? = null,
        bannerHighlight: Boolean = false,
        spotlightSeat: Seat? = null,
        spotlightTile: TileInstance? = null,
        soundHint: String? = null
    ) {
        if (clients.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            for ((seat, conn) in clients) {
                val redacted = StateRedactor.redactForSeat(state, seat)
                val msg = LanMessage.GameStateSync(
                    state = redacted,
                    bannerSeat = bannerSeat,
                    bannerText = bannerText,
                    bannerHighlight = bannerHighlight,
                    spotlightSeat = spotlightSeat,
                    spotlightTile = spotlightTile,
                    soundHint = soundHint
                )
                conn.send(LanProtocol.encode(msg))
            }
        }
    }

    fun stop(reason: String = "房主已关闭房间") {
        acceptJob?.cancel()
        acceptJob = null
        val snapshotClients = clients.values.toList()
        clients.clear()
        val ss = serverSocket
        serverSocket = null
        try {
            ss?.close()
        } catch (_: Throwable) {
        }
        if (snapshotClients.isNotEmpty()) {
            val closedMsg = LanProtocol.encode(LanMessage.HostClosed(reason))
            if (scope.isActive) {
                scope.launch(Dispatchers.IO) {
                    for (conn in snapshotClients) {
                        conn.send(closedMsg)
                        conn.close()
                    }
                }
            } else {
                for (conn in snapshotClients) {
                    conn.close()
                }
            }
        }
    }

    private fun handleIncomingSocket(socket: Socket) {
        var assigned: ClientConn? = null
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            val firstLine = reader.readLine() ?: run {
                socket.close()
                return
            }
            val hello = LanProtocol.decode(firstLine) as? LanMessage.Hello ?: run {
                writer.write(LanProtocol.encode(LanMessage.ErrorMsg("协议握手失败")))
                writer.newLine()
                writer.flush()
                socket.close()
                return
            }

            val seatOrNull = synchronized(seatLock) {
                if (inGame) return@synchronized null
                seatOrder.firstOrNull { !clients.containsKey(it) }?.also { seat ->
                    val conn = ClientConn(seat, hello.nickname, socket, writer)
                    clients[seat] = conn
                    assigned = conn
                }
            }
            val conn = assigned
            if (seatOrNull == null || conn == null) {
                val msg = if (inGame) "房间已开局，暂时无法加入" else "房间已满（4/4）"
                writer.write(LanProtocol.encode(LanMessage.ErrorMsg(msg)))
                writer.newLine()
                writer.flush()
                socket.close()
                return
            }

            socket.soTimeout = 0
            val snap = buildSnapshot()
            conn.send(LanProtocol.encode(LanMessage.Welcome(conn.seat, snap)))
            onRoomChanged(snap)
            broadcastRaw(LanProtocol.encode(LanMessage.RoomUpdate(snap)), exclude = conn.seat)

            while (!socket.isClosed) {
                val line = reader.readLine() ?: break
                val msg = LanProtocol.decode(line) ?: continue
                when (msg) {
                    is LanMessage.Ping -> conn.send(LanProtocol.encode(LanMessage.Pong(msg.ts)))
                    LanMessage.Leave -> break
                    else -> onClientMessage(conn.seat, msg)
                }
            }
        } catch (_: Throwable) {
        } finally {
            val conn = assigned
            if (conn != null) {
                val removed = synchronized(seatLock) {
                    if (clients[conn.seat] === conn) {
                        clients.remove(conn.seat)
                        true
                    } else false
                }
                conn.close()
                if (removed) {
                    val snap = buildSnapshot()
                    onRoomChanged(snap)
                    broadcastRaw(LanProtocol.encode(LanMessage.RoomUpdate(snap)))
                    onClientDisconnected(conn.seat, conn.nickname)
                }
            } else {
                try {
                    socket.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun broadcastRaw(line: String, exclude: Seat? = null) {
        scope.launch(Dispatchers.IO) {
            for ((seat, conn) in clients) {
                if (seat != exclude) conn.send(line)
            }
        }
    }
}
