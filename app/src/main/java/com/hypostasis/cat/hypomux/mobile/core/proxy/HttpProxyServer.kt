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
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Minimal HTTP proxy: supports `CONNECT host:port` (HTTPS tunneling) and
 * absolute-URI forwarding for plain HTTP. Like [Socks5Server], each upstream
 * connection is routed through the [ConnectionScheduler] so concurrent HTTP
 * downloads are spread across the aggregated networks.
 */
class HttpProxyServer(
    private val port: Int,
    private val binder: NetworkBinder,
    private val scheduler: ConnectionScheduler,
    private val monitor: ThroughputMonitor,
    private var onConnect: (Socks5Server.Conn) -> Unit,
    private var onClose: (Socks5Server.Conn) -> Unit,
) {
    /** Re-point the connect/close callbacks once the engine is wired up. */
    fun rewireCallbacks(onConnect: (Socks5Server.Conn) -> Unit, onClose: (Socks5Server.Conn) -> Unit) {
        this.onConnect = onConnect
        this.onClose = onClose
    }
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private val idGen = java.util.concurrent.atomic.AtomicLong(0)

    val isRunning: Boolean get() = serverSocket?.isClosed == false

    fun start() {
        if (serverSocket != null) return
        serverSocket = ServerSocket(port, 64, InetAddress.getByName("127.0.0.1"))
        scope = CoroutineScope(Dispatchers.IO + Job())
        scope!!.launch { acceptLoop() }
        Log.i(TAG, "HTTP proxy listening on 127.0.0.1:$port")
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        scope?.cancel()
        serverSocket = null
        scope = null
    }

    private suspend fun acceptLoop() {
        val server = serverSocket ?: return
        while (true) {
            val client = try { server.accept() } catch (e: IOException) {
                if (server.isClosed) break
                continue
            }
            scope?.launch { handle(client) }
        }
    }

    private suspend fun handle(client: Socket) {
        var upstream: Socket? = null
        var conn: Socks5Server.Conn? = null
        try {
            client.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
            val output = client.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val headers = mutableListOf<String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                headers.add(line)
            }
            val parts = requestLine.split(' ')
            if (parts.size < 3) { writeStatus(output, 400); return }
            val method = parts[0].uppercase()
            val target = parts[1]

            if (method == "CONNECT") {
                val (host, dstPort) = parseHostPort(target, 443)
                val (network, decision) = scheduler.select(host, null, null)
                upstream = Socket(); upstream.tcpNoDelay = true
                if (network != null) binder.bindSocket(upstream, network.network)
                try {
                    upstream.connect(InetSocketAddress(host, dstPort), 15_000)
                } catch (e: IOException) {
                    writeStatus(output, 502); return
                }
                writeStatus(output, 200)
                conn = Socks5Server.Conn(
                    id = idGen.incrementAndGet(),
                    host = host, port = dstPort,
                    adapterId = network?.let { binder.networkId(it.network) },
                    actionName = decision.action.name,
                )
                onConnect(conn)
                pump(client, upstream, conn.adapterId)
            } else {
                // Absolute-URI form: GET http://host/path HTTP/1.1
                val uri = runCatching { java.net.URI(target) }.getOrNull()
                if (uri == null || uri.host == null) {
                    writeStatus(output, 400); return
                }
                val host = uri.host
                val dstPort = uri.port.takeIf { it > 0 } ?: if (uri.scheme.equals("https", true)) 443 else 80
                val (network, decision) = scheduler.select(host, null, null)
                upstream = Socket(); upstream.tcpNoDelay = true
                if (network != null) binder.bindSocket(upstream, network.network)
                try {
                    upstream.connect(InetSocketAddress(host, dstPort), 15_000)
                } catch (e: IOException) {
                    writeStatus(output, 502); return
                }
                val originReq = buildString {
                    append(method).append(' ').append(uri.rawPath.ifEmpty { "/" })
                    uri.rawQuery?.let { append('?').append(it) }
                    append(" HTTP/1.1\r\n")
                    for (h in headers) {
                        // Drop proxy-specific headers; keep most as-is.
                        if (h.startsWith("Proxy-", ignoreCase = true)) continue
                        append(h).append("\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                val upOut = upstream.getOutputStream()
                upOut.write(originReq.toByteArray(Charsets.ISO_8859_1)); upOut.flush()
                conn = Socks5Server.Conn(
                    id = idGen.incrementAndGet(),
                    host = host, port = dstPort,
                    adapterId = network?.let { binder.networkId(it.network) },
                    actionName = decision.action.name,
                )
                onConnect(conn)
                pump(client, upstream, conn.adapterId)
            }
        } catch (e: IOException) {
            // ignore client resets
        } finally {
            runCatching { upstream?.close() }
            runCatching { client.close() }
            conn?.let { onClose(it) }
        }
    }

    private fun pump(client: Socket, upstream: Socket, adapterId: String?) {
        bidirectionalPipe(client, upstream, adapterId, monitor)
    }

    private fun writeStatus(out: OutputStream, code: Int) {
        val phrase = when (code) {
            200 -> "Connection established"
            400 -> "Bad Request"
            502 -> "Bad Gateway"
            else -> "Error"
        }
        runCatching {
            out.write("HTTP/1.1 $code $phrase\r\nProxy-Agent: HypoMux\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
        }
    }

    private fun parseHostPort(target: String, defaultPort: Int): Pair<String, Int> {
        val colon = target.lastIndexOf(':')
        return if (colon > 0 && target.indexOf(':') == colon) {
            target.substring(0, colon) to (target.substring(colon + 1).toIntOrNull() ?: defaultPort)
        } else {
            target to defaultPort
        }
    }

    companion object { private const val TAG = "HypoMux/HttpProxy" }
}
