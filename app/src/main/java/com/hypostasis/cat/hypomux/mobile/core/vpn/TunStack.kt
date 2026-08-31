package com.hypostasis.cat.hypomux.mobile.core.vpn

import android.os.ParcelFileDescriptor
import com.hypostasis.cat.hypomux.mobile.core.engine.AggregationEngine

/**
 * SPI that owns full-traffic processing for the TUN interface.
 *
 * Faithful to HypoMux desktop: the desktop app does **not** implement its own
 * TCP stack either — it delegates TUN processing to `sing-box.exe`. This
 * interface is the Android equivalent of that seam. A production build wires in
 * sing-box for Android (or another userspace TCP stack) here; the default
 * [NoOpTunStack] only handles UDP/DNS forwarding and otherwise drops packets.
 *
 * Why this is necessary: VpnService delivers raw IP packets. TCP needs sequence
 * numbers, retransmission, congestion control and a NAT table — reimplementing
 * that correctly is exactly what sing-box already does, so reusing it (like
 * desktop) is the right call instead of shipping a half-correct stack.
 */
interface TunStack {
    /** Called once the TUN [fd] is established. Run blocking I/O on a worker. */
    fun start(fd: ParcelFileDescriptor, engine: AggregationEngine)

    /** Called when the TUN is being torn down. Must release all resources. */
    fun stop()
}

/** Default stack: parses packets, forwards UDP/53 DNS, drops TCP (needs sing-box). */
class NoOpTunStack : TunStack {
    @Volatile private var running = false
    private var thread: Thread? = null

    override fun start(fd: ParcelFileDescriptor, engine: AggregationEngine) {
        if (running) return
        running = true
        thread = Thread({ captureLoop(fd, engine) }, "hypomux-tun").apply { isDaemon = true; start() }
    }

    private fun captureLoop(fd: ParcelFileDescriptor, engine: AggregationEngine) {
        val input = java.io.FileInputStream(fd.fileDescriptor)
        val output = java.io.FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32 * 1024)
        val dns = DnsForwarder(engine)
        try {
            while (running) {
                val n = input.read(buf)
                if (n <= 0) break
                when (val pkt = PacketParser.parse(buf, n)) {
                    is ParsedPacket.Udp -> if (pkt.dstPort == 53) {
                        dns.handle(buf, n, output)
                    }
                    is ParsedPacket.Tcp, is ParsedPacket.Other, ParsedPacket.Unsupported -> {
                        // TCP/ICMP need a userspace stack (sing-box). Dropped by default.
                    }
                }
            }
        } catch (_: InterruptedException) {
            // stop requested
        } catch (e: Exception) {
            android.util.Log.w("HypoMux/TunStack", "tun loop ended: ${e.message}")
        } finally {
            runCatching { fd.close() }
        }
    }

    override fun stop() {
        running = false
        thread?.interrupt()
    }
}
