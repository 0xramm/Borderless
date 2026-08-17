package com.oxramm.borderless_sender.net

import android.util.Log
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "ForwardingSession"
private const val CONNECT_TIMEOUT_MS = 3000
private const val HEARTBEAT_INTERVAL_MS = 4000L
private const val RECONNECT_DELAY_MS = 3000L

/**
 * Owns the TCP socket (keyboard/buttons/wheel/control) and UDP socket (mouse moves) to the
 * PC receiver. All socket I/O runs on background threads so it never blocks the input-capture
 * (main) thread.
 *
 * Also detects and recovers from silently-dead connections (Wi-Fi power saving, a router
 * dropping an idle NAT mapping, PC sleep, etc.): without any traffic, a TCP connection can look
 * "connected" on both ends for a long time after the network path actually broke, especially
 * since mouse movement rides UDP, which never reports send failures. A periodic heartbeat plus
 * a read loop (so we notice if the PC closes us) plus an idle-timeout on the PC side together
 * turn "silently stuck until the user manually reconnects" into "auto-recovers within seconds".
 */
class ForwardingSession {
    private val tcpExecutor = Executors.newSingleThreadExecutor()
    private val readExecutor = Executors.newSingleThreadExecutor()
    private val udpExecutor = Executors.newSingleThreadExecutor()
    private val schedulerExecutor = Executors.newSingleThreadScheduledExecutor()
    private val sendQueue = LinkedBlockingQueue<ByteArray>()
    private val mouseSeq = AtomicInteger(0)
    private val lossLock = Any()

    // Reused across every mouse-move send (only ever touched from udpExecutor, so no
    // synchronization needed) to avoid allocating a new buffer per event - matters at high
    // mouse polling rates where this is by far the hottest path in the app.
    private val mouseSendBuffer = ByteArray(8)

    @Volatile private var socket: Socket? = null
    @Volatile private var udpSocket: DatagramSocket? = null
    @Volatile private var remoteAddress: InetAddress? = null
    @Volatile private var remotePort: Int = 0
    @Volatile private var lastHost: String? = null
    @Volatile private var userInitiatedDisconnect = false
    @Volatile private var handlingLoss = false
    @Volatile private var heartbeatFuture: ScheduledFuture<*>? = null
    @Volatile var isConnected: Boolean = false
        private set

    /** Fired whenever isConnected flips in either direction (including auto-reconnect), so the UI/notification can reflect it without polling. */
    var onConnectionStateChanged: (() -> Unit)? = null

    fun connect(host: String, port: Int, onResult: (Boolean) -> Unit) {
        userInitiatedDisconnect = false
        lastHost = host
        remotePort = port
        tcpExecutor.execute {
            try {
                val s = Socket()
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket = s
                remoteAddress = InetAddress.getByName(host)
                udpSocket = DatagramSocket()
                isConnected = true
                handlingLoss = false
                startWriteLoop(s.getOutputStream())
                startReadLoop(s.getInputStream())
                startHeartbeat()
                onConnectionStateChanged?.invoke()
                onResult(true)
            } catch (e: Exception) {
                Log.w(TAG, "connect failed", e)
                isConnected = false
                onResult(false)
            }
        }
    }

    private fun startWriteLoop(out: OutputStream) {
        tcpExecutor.execute {
            try {
                // A plain take() would block forever once the queue runs dry, which - since
                // this loop shares tcpExecutor with connect() - would wedge every future
                // (re)connect attempt behind it the moment the read loop notices the connection
                // died with nothing queued to send. Poll with a timeout instead so we notice
                // isConnected flipping false and exit promptly either way.
                while (isConnected) {
                    val packet = sendQueue.poll(500, TimeUnit.MILLISECONDS) ?: continue
                    out.write(packet)
                    out.flush()
                }
            } catch (e: InterruptedException) {
                // loop is exiting
            } catch (e: Exception) {
                Log.w(TAG, "write loop ended", e)
                handleConnectionLost()
            }
        }
    }

    /** We don't expect the PC to send anything back today, but a blocking read is how we notice it closing the socket (idle timeout, exit, etc.) instead of never finding out. */
    private fun startReadLoop(input: java.io.InputStream) {
        readExecutor.execute {
            val buffer = ByteArray(64)
            try {
                while (isConnected) {
                    val n = input.read(buffer)
                    if (n < 0) {
                        handleConnectionLost()
                        return@execute
                    }
                }
            } catch (e: Exception) {
                handleConnectionLost()
            }
        }
    }

    private fun startHeartbeat() {
        heartbeatFuture = schedulerExecutor.scheduleWithFixedDelay(
            { enqueue(PacketCodec.heartbeat()) },
            HEARTBEAT_INTERVAL_MS, HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS
        )
    }

    private fun handleConnectionLost() {
        synchronized(lossLock) {
            if (handlingLoss || !isConnected) return
            handlingLoss = true
        }
        isConnected = false
        heartbeatFuture?.cancel(false)
        runCatching { socket?.close() }
        runCatching { udpSocket?.close() }
        onConnectionStateChanged?.invoke()
        if (!userInitiatedDisconnect) scheduleReconnect()
    }

    private fun scheduleReconnect() {
        val host = lastHost ?: return
        val port = remotePort
        schedulerExecutor.schedule({
            if (userInitiatedDisconnect) return@schedule
            connect(host, port) { success -> if (!success && !userInitiatedDisconnect) scheduleReconnect() }
        }, RECONNECT_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    fun sendKeyDown(hidUsage: Byte, modifiers: Byte) =
        enqueue(PacketCodec.keyEvent(PacketType.KEY_DOWN, hidUsage, modifiers))

    fun sendKeyUp(hidUsage: Byte, modifiers: Byte) =
        enqueue(PacketCodec.keyEvent(PacketType.KEY_UP, hidUsage, modifiers))

    fun sendMouseButtonDown(button: Byte) =
        enqueue(PacketCodec.mouseButton(PacketType.MOUSE_BUTTON_DOWN, button))

    fun sendMouseButtonUp(button: Byte) =
        enqueue(PacketCodec.mouseButton(PacketType.MOUSE_BUTTON_UP, button))

    fun sendMouseWheel(deltaVertical: Short, deltaHorizontal: Short) =
        enqueue(PacketCodec.mouseWheel(deltaVertical, deltaHorizontal))

    /** Loss-tolerant: fire-and-forget over UDP, no retry - a newer move packet supersedes a dropped one. */
    fun sendMouseMove(dx: Short, dy: Short) {
        if (!isConnected) return
        val address = remoteAddress ?: return
        val seq = mouseSeq.incrementAndGet()
        udpExecutor.execute {
            val buf = mouseSendBuffer
            buf[0] = (seq ushr 24).toByte()
            buf[1] = (seq ushr 16).toByte()
            buf[2] = (seq ushr 8).toByte()
            buf[3] = seq.toByte()
            buf[4] = (dx.toInt() ushr 8).toByte()
            buf[5] = dx.toByte()
            buf[6] = (dy.toInt() ushr 8).toByte()
            buf[7] = dy.toByte()
            runCatching {
                udpSocket?.send(DatagramPacket(buf, buf.size, address, remotePort))
            }.onFailure { Log.w(TAG, "udp send failed", it) }
        }
    }

    private fun enqueue(packet: ByteArray) {
        if (isConnected) sendQueue.offer(packet)
    }

    fun disconnect() {
        userInitiatedDisconnect = true
        val wasConnected = isConnected
        isConnected = false
        heartbeatFuture?.cancel(false)
        if (wasConnected) sendQueue.offer(PacketCodec.disconnect())
        tcpExecutor.execute { runCatching { socket?.close() } }
        udpExecutor.execute { runCatching { udpSocket?.close() } }
    }
}
