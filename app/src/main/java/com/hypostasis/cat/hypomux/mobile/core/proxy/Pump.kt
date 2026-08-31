package com.hypostasis.cat.hypomux.mobile.core.proxy

import com.hypostasis.cat.hypomux.mobile.core.net.ThroughputMonitor
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * Bidirectional byte pump between two sockets, returning the number of bytes
 * copied in each direction. Used by both [Socks5Server] and [HttpProxyServer].
 *
 * Two daemon threads shuttle bytes; when either side EOFs we half-close both
 * directions so the peer unblocks, then join. Returns (clientToUpstream,
 * upstreamToClient) byte counts for throughput accounting.
 */
fun bidirectionalPipe(
    client: Socket,
    upstream: Socket,
    adapterId: String?,
    monitor: ThroughputMonitor?,
): Pair<Long, Long> {
    var upBytes = 0L
    var downBytes = 0L

    val c2u = Thread {
        upBytes = copyUntilEof(client.getInputStream(), upstream.getOutputStream())
        runCatching { upstream.shutdownOutput() }
        runCatching { client.shutdownInput() }
    }.apply { isDaemon = true; name = "hypomux-c2u-${adapterId ?: "direct"}" }

    val u2c = Thread {
        downBytes = copyUntilEof(upstream.getInputStream(), client.getOutputStream())
        runCatching { client.shutdownOutput() }
        runCatching { upstream.shutdownInput() }
    }.apply { isDaemon = true; name = "hypomux-u2c-${adapterId ?: "direct"}" }

    c2u.start(); u2c.start()
    c2u.join(); u2c.join()

    if (monitor != null && adapterId != null) {
        // record(id, rx=upstream, tx=downstream) — matches ThroughputMonitor.snapshot mapping.
        monitor.record(adapterId, rx = upBytes, tx = downBytes)
    }
    return upBytes to downBytes
}

private fun copyUntilEof(input: InputStream, output: OutputStream): Long {
    val buf = ByteArray(16 * 1024)
    var total = 0L
    try {
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            output.write(buf, 0, n)
            output.flush()
            total += n
        }
    } catch (_: IOException) {
        // peer reset or half-close; stop copying
    }
    return total
}
