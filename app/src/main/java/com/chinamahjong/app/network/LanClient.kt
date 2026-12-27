package com.chinamahjong.app.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

class LanClient(
    private val scope: CoroutineScope,
    private val onMessage: (LanMessage) -> Unit,
    private val onDisconnected: (String) -> Unit
) {
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private var pingJob: Job? = null
    private val sendLock = Any()

    @Volatile
    private var closingIntentionally = false

    fun connect(hostIp: String, port: Int, nickname: String) {
        disconnect(sendLeave = false)
        closingIntentionally = false

        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val sock = Socket()
                sock.connect(InetSocketAddress(hostIp, port), 5000)
                sock.tcpNoDelay = true
                val r = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val w = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                socket = sock
                writer = w

                sendInternal(LanProtocol.encode(LanMessage.Hello(nickname)))

                pingJob = scope.launch(Dispatchers.IO) {
                    while (isActive && !sock.isClosed) {
                        delay(3000L)
                        if (!sendInternal(LanProtocol.encode(LanMessage.Ping(System.currentTimeMillis())))) {
                            break
                        }
                    }
                }

                while (isActive && !sock.isClosed) {
                    val line = r.readLine() ?: break
                    val msg = LanProtocol.decode(line) ?: continue
                    if (msg is LanMessage.Pong) continue
                    onMessage(msg)
                    if (msg is LanMessage.HostClosed || msg is LanMessage.ErrorMsg) {
                        closingIntentionally = true
                        break
                    }
                }
                if (!closingIntentionally) {
                    onDisconnected("与房主连接已断开")
                }
            } catch (t: Throwable) {
                if (!closingIntentionally) {
                    onDisconnected("连接失败：${t.message ?: "请检查是否在同一Wi-Fi或热点下"}")
                }
            } finally {
                cleanupSocket()
            }
        }
    }

    fun send(msg: LanMessage) {
        scope.launch(Dispatchers.IO) {
            sendInternal(LanProtocol.encode(msg))
        }
    }

    fun disconnect(sendLeave: Boolean = true) {
        closingIntentionally = true
        val oldSocket = socket
        val oldWriter = writer
        socket = null
        writer = null
        pingJob?.cancel()
        readerJob?.cancel()
        pingJob = null
        readerJob = null
        if (sendLeave && oldWriter != null && scope.isActive) {
            scope.launch(Dispatchers.IO) {
                try {
                    synchronized(sendLock) {
                        oldWriter.write(LanProtocol.encode(LanMessage.Leave))
                        oldWriter.newLine()
                        oldWriter.flush()
                    }
                } catch (_: Throwable) {
                } finally {
                    try {
                        oldSocket?.close()
                    } catch (_: Throwable) {
                    }
                }
            }
        } else {
            try {
                oldSocket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun sendInternal(line: String): Boolean {
        val w = writer ?: return false
        return try {
            synchronized(sendLock) {
                w.write(line)
                w.newLine()
                w.flush()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun cleanupSocket() {
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        socket = null
        writer = null
    }
}
