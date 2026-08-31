package com.hypostasis.cat.hypomux.mobile.core.routing

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Minimal IPv4/IPv6 CIDR matcher. Parses "a.b.c.d/nn" or a bare address (/32).
 */
object CidrMatcher {

    fun parse(text: String): Cidr? {
        val s = text.trim()
        if (s.isEmpty()) return null
        val slash = s.indexOf('/')
        val (addrPart, prefixPart) = if (slash >= 0) {
            s.substring(0, slash) to s.substring(slash + 1)
        } else {
            s to null
        }
        val addr = runCatching { InetAddress.getByName(addrPart) }.getOrNull() ?: return null
        val maxPrefix = if (addr is Inet4Address) 32 else 128
        val prefix = prefixPart?.toIntOrNull() ?: maxPrefix
        if (prefix < 0 || prefix > maxPrefix) return null
        return Cidr(addr, prefix)
    }

    data class Cidr(val address: InetAddress, val prefix: Int) {
        fun contains(target: InetAddress): Boolean {
            val a = address.address
            val b = target.address
            if (a.size != b.size) return false
            if (address is Inet4Address != target is Inet4Address) return false
            if (address is Inet6Address != target is Inet6Address) return false
            val fullBytes = prefix / 8
            val remainderBits = prefix % 8
            for (i in 0 until fullBytes) {
                if (a[i] != b[i]) return false
            }
            if (remainderBits == 0) return true
            val mask = (0xFF shl (8 - remainderBits)).toByte()
            return (a[fullBytes].toInt() and mask.toInt() and 0xFF) ==
                (b[fullBytes].toInt() and mask.toInt() and 0xFF)
        }
    }
}
