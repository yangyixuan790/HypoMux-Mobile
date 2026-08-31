package com.hypostasis.cat.hypomux.mobile.core.vpn

import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parsed view of a single IP packet read from the TUN interface.
 *
 * Only the fields the capture layer needs to make a scheduling decision are
 * decoded. Full TCP reassembly is intentionally out of scope — see [TunStack].
 */
sealed class ParsedPacket {
    data class Tcp(
        val srcIp: InetAddress,
        val dstIp: InetAddress,
        val srcPort: Int,
        val dstPort: Int,
        val protocol: Int,
    ) : ParsedPacket()

    data class Udp(
        val srcIp: InetAddress,
        val dstIp: InetAddress,
        val srcPort: Int,
        val dstPort: Int,
    ) : ParsedPacket()

    data class Other(val version: Int) : ParsedPacket()
    object Unsupported : ParsedPacket()
}

object PacketParser {
    const val PROTO_ICMP = 1
    const val PROTO_TCP = 6
    const val PROTO_UDP = 17

    fun parse(buf: ByteArray, length: Int): ParsedPacket {
        if (length < 1) return ParsedPacket.Unsupported
        val version = (buf[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> parseV4(buf, length)
            6 -> ParsedPacket.Other(6) // IPv6 parsing left to the tun stack implementation
            else -> ParsedPacket.Unsupported
        }
    }

    private fun parseV4(buf: ByteArray, length: Int): ParsedPacket {
        if (length < 20) return ParsedPacket.Unsupported
        val ihl = (buf[0].toInt() and 0x0F) * 4
        if (length < ihl) return ParsedPacket.Unsupported
        val proto = buf[9].toInt() and 0xFF
        val src = InetAddress.getByAddress(buf.copyOfRange(12, 16))
        val dst = InetAddress.getByAddress(buf.copyOfRange(16, 20))
        if (length < ihl + 8) return ParsedPacket.Other(4)
        val srcPort = ((buf[ihl].toInt() and 0xFF) shl 8) or (buf[ihl + 1].toInt() and 0xFF)
        val dstPort = ((buf[ihl + 2].toInt() and 0xFF) shl 8) or (buf[ihl + 3].toInt() and 0xFF)
        return when (proto) {
            PROTO_TCP -> ParsedPacket.Tcp(src, dst, srcPort, dstPort, PROTO_TCP)
            PROTO_UDP -> ParsedPacket.Udp(src, dst, srcPort, dstPort)
            else -> ParsedPacket.Other(4)
        }
    }
}
