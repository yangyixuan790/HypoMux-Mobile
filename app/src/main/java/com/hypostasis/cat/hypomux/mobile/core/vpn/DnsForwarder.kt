package com.hypostasis.cat.hypomux.mobile.core.vpn

import com.hypostasis.cat.hypomux.mobile.core.engine.AggregationEngine
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Forwards UDP/53 DNS queries read from the TUN through a bound network and
 * writes the synthesized reply back. This is the one UDP flow the default
 * [NoOpTunStack] fully implements, because it's stateless and tractable — and
 * because hijacking DNS is exactly what HypoMux desktop does in TUN mode.
 *
 * The query is sent to a public resolver over the chosen physical link so that
 * DNS itself participates in multi-link behavior where useful.
 */
class DnsForwarder(private val engine: AggregationEngine) {

    private val resolvers = arrayOf("223.5.5.5", "119.29.29.29", "1.1.1.1", "8.8.8.8")
    private var resolverIndex = 0

    fun handle(packet: ByteArray, length: Int, tunOut: OutputStream) {
        if (length < 28) return
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (length < ihl + 8) return
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsPayload = packet.copyOfRange(ihl + 8, length)
        val (network, _) = engine.scheduler.select(null, null, null)
        val resolver = nextResolver()

        val socket = DatagramSocket()
        socket.soTimeout = 3000
        try {
            if (network != null) engine.binder.bindSocket(socket, network.network)
            socket.send(DatagramPacket(dnsPayload, dnsPayload.size, InetAddress.getByName(resolver), 53))
            val replyBuf = ByteArray(4096)
            val reply = DatagramPacket(replyBuf, replyBuf.size)
            socket.receive(reply)
            val replyPayload = reply.data.copyOfRange(0, reply.length)
            val ipReply = buildV4UdpPacket(
                src = dstIp, dst = srcIp, srcPort = 53, dstPort = srcPort, payload = replyPayload
            )
            tunOut.write(ipReply)
            tunOut.flush()
            network?.let { engine.monitor.record(engine.binder.networkId(it.network), rx = 0, tx = ipReply.size.toLong()) }
        } catch (_: Exception) {
            // resolver unreachable; drop silently
        } finally {
            socket.close()
        }
    }

    private fun nextResolver(): String {
        val r = resolvers[resolverIndex % resolvers.size]
        resolverIndex++
        return r
    }

    private fun buildV4UdpPacket(
        src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)
        // IPv4 header (no options)
        out[0] = 0x45.toByte()
        out[1] = 0x00
        out[2] = ((totalLen shr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = 0x00; out[5] = 0x00 // identification
        out[6] = 0x40.toByte(); out[7] = 0x00 // don't fragment
        out[8] = 0x40; out[9] = 0x00 // TTL 64
        out[10] = 17; out[11] = 0x00 // UDP, checksum 0 (header)
        System.arraycopy(src, 0, out, 12, 4)
        System.arraycopy(dst, 0, out, 16, 4)
        // header checksum
        val hcs = checksum(out, 20)
        out[10] = ((hcs shr 8) and 0xFF).toByte()
        out[11] = (hcs and 0xFF).toByte()
        // UDP header
        out[20] = ((srcPort shr 8) and 0xFF).toByte()
        out[21] = (srcPort and 0xFF).toByte()
        out[22] = ((dstPort shr 8) and 0xFF).toByte()
        out[23] = (dstPort and 0xFF).toByte()
        out[24] = ((udpLen shr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()
        out[26] = 0x00; out[27] = 0x00 // UDP checksum optional in IPv4, leave 0
        System.arraycopy(payload, 0, out, 28, payload.size)
        return out
    }

    private fun checksum(buf: ByteArray, len: Int): Int {
        var sum = 0L
        var i = 0
        while (i + 1 < len) {
            sum += ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < len) sum += (buf[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv().toInt() and 0xFFFF)
    }
}
