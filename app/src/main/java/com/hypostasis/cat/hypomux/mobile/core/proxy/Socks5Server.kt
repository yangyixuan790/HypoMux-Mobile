package com.hypostasis.cat.hypomux.mobile.core.proxy

import android.util.Log
import com.hypostasis.cat.hypomux.mobile.core.engine.ConnectionScheduler
import com.hypostasis.cat.hypomux.mobile.core.net.NetworkBinder
import com.hypostasis.cat.hypomux.mobile.core.net.ThroughputMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A minimal RFC 1928 SOCKS5 server with no-auth that delegates each upstream
 * connection to the [ConnectionScheduler]. The scheduler decides which physical
 * [android.net.Network] the upstream socket binds to, realizing multi-link
 * aggregation exactly like HypoMux desktop's system-proxy mode.
 */
class Socks5Server(
    private val port: Int,
    private val binder: NetworkBinder,
    private val scheduler: ConnectionScheduler,
    private val monitor: ThroughputMonitor,
    private var onConnect: (Conn) -> Unit,
    private var onClose: (Conn) -> Unit,
) {
    /** Re-point the connect/close callbacks once the engine is wired up. */
    fun rewireCallbacks(onConnect: (Conn) -> Unit, onClose: (Conn) -> Unit) {
        this.onConnect = onConnect
        this.onClose = onClose
    }
    data class Conn(
        val id: Long,
        val host: String?,
        val port: Int,
        val adapterId: String?,
        val actionName: String,
        val appPackage: String? = null,
    )

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private val idGen = java.util.concurrent.atomic.AtomicLong(0)

    val isRunning: Boolean get() = serverSocket?.isClosed == false

    fun start() {
        if (serverSocket != null) return
        serverSocket = ServerSocket(port, 64, InetAddress.getByName("127.0.0.1"))
        scope = CoroutineScope(Dispatchers.IO + Job())
        acceptJob = scope!!.launch { acceptLoop() }
        Log.i(TAG, "SOCKS5 listening on 127.0.0.1:$port")
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        scope?.cancel()
        serverSocket = null
        scope = null
        acceptJob = null
    }

    private suspend fun acceptLoop() {
        val server = serverSocket ?: return
        while (true) {
            val client = try {
                server.accept()
            } catch (e: IOException) {
                if (server.isClosed) break
                Log.w(TAG, "accept failed: ${e.message}"); continue
            }
            scope?.launch { handle(client) }
        }
    }

    private suspend fun handle(client: Socket) {
        var upstream: Socket? = null
        var conn: Conn? = null
        try {
            client.tcpNoDelay = true
            val input = DataInputStream(client.getInputStream())
            val output = client.getOutputStream()

            // --- greeting ---
            val ver = input.readUnsignedByte()
            if (ver != 5) return replyAbort(output)
            val nMethods = input.readUnsignedByte()
            val methods = ByteArray(nMethods).also { input.readFully(it) }
            if (0x00 !in methods) {
                output.write(byteArrayOf(0x05, 0xFF.toByte())); output.flush(); return
            }
            output.write(byteArrayOf(0x05, 0x00)); output.flush()

            // --- request ---
            val rVer = input.readUnsignedByte()
            if (rVer != 5) return replyAbort(output)
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            val host: String?
            val destIp: InetAddress?
            when (atyp) {
                0x01 -> {
                    val raw = ByteArray(4).also { input.readFully(it) }
                    destIp = InetAddress.getByAddress(raw)
                    host = destIp.hostAddress
                }
                0x03 -> {
                    val len = input.readUnsignedByte()
                    val name = ByteArray(len).also { input.readFully(it) }.toString(Charsets.US_ASCII)
                    host = name
                    // Defer resolution until after scheduling so per-link DNS could
                    // be applied; here we resolve via the bound network's resolver.
                    destIp = null
                }
                0x04 -> {
                    val raw = ByteArray(16).also { input.readFully(it) }
                    destIp = InetAddress.getByAddress(raw)
                    host = destIp.hostAddress
                }
                else -> return replyReject(output, 0x08)
            }
            val dstPort = input.readUnsignedShort()
            if (cmd != 0x01) return replyReject(output, 0x07) // only CONNECT

            // --- schedule onto a physical network ---
            val (network, decision) = scheduler.select(host, destIp, appPackage = null)
            upstream = Socket()
            upstream.tcpNoDelay = true
            if (network != null) {
                binder.bindSocket(upstream, network.network)
            }
            val resolvedIp = destIp ?: withContext(Dispatchers.IO) {
                runCatching { InetAddress.getByName(host) }.getOrNull()
            }
            val targetAddr = resolvedIp?.let { InetSocketAddress(it, dstPort) }
                ?: InetSocketAddress(host, dstPort)
            try {
                upstream.connect(targetAddr, 15_000)
            } catch (e: IOException) {
                return replyReject(output, 0x05) // connection refused
            }

            // --- reply success ---
            val bnd = upstream.localAddress?.address ?: ByteArray(4)
            val bndPort = upstream.localPort
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01))
            output.write(bnd)
            output.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort(bndPort.toShort()).array())
            output.flush()

            conn = Conn(
                id = idGen.incrementAndGet(),
                host = host,
                port = dstPort,
                adapterId = network?.let { binder.networkId(it.network) },
                actionName = decision.action.name,
            )
            onConnect(conn)
            pump(client, upstream, conn.adapterId)
        } catch (e: IOException) {
            // client disconnects etc.
        } finally {
            runCatching { upstream?.close() }
            runCatching { client.close() }
            conn?.let { onClose(it) }
        }
    }

    private fun pump(client: Socket, upstream: Socket, adapterId: String?) {
        bidirectionalPipe(client, upstream, adapterId, monitor)
    }

    private fun replyAbort(out: java.io.OutputStream) {
        runCatching { out.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0)); out.flush() }
    }

    private fun replyReject(out: java.io.OutputStream, rep: Int) {
        runCatching {
            out.write(byteArrayOf(0x05, rep.toByte(), 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            out.flush()
        }
    }

    companion object { private const val TAG = "HypoMux/Socks5" }
}
