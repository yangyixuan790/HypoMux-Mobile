package com.hypostasis.cat.hypomux.mobile.core.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class CidrMatcherTest {

    @Test
    fun `parses IPv4 with prefix`() {
        val cidr = CidrMatcher.parse("192.168.1.0/24")
        assertEquals(24, cidr?.prefix)
        assertEquals("192.168.1.0", cidr?.address?.hostAddress)
    }

    @Test
    fun `parses bare IPv4 as slash32`() {
        val cidr = CidrMatcher.parse("10.0.0.5")
        assertEquals(32, cidr?.prefix)
    }

    @Test
    fun `returns null for invalid address`() {
        assertNull(CidrMatcher.parse("not-an-ip"))
        assertNull(CidrMatcher.parse(""))
        assertNull(CidrMatcher.parse("192.168.1.0/99"))
        assertNull(CidrMatcher.parse("192.168.1.0/-1"))
    }

    @Test
    fun `contains matches inside IPv4 range`() {
        val cidr = CidrMatcher.parse("192.168.1.0/24")!!
        assertTrue(cidr.contains(InetAddress.getByName("192.168.1.0")))
        assertTrue(cidr.contains(InetAddress.getByName("192.168.1.255")))
        assertTrue(cidr.contains(InetAddress.getByName("192.168.1.100")))
    }

    @Test
    fun `contains rejects outside IPv4 range`() {
        val cidr = CidrMatcher.parse("192.168.1.0/24")!!
        assertFalse(cidr.contains(InetAddress.getByName("192.168.2.1")))
        assertFalse(cidr.contains(InetAddress.getByName("10.0.0.1")))
    }

    @Test
    fun `slash8 covers full octet`() {
        val cidr = CidrMatcher.parse("10.0.0.0/8")!!
        assertTrue(cidr.contains(InetAddress.getByName("10.255.255.255")))
        assertFalse(cidr.contains(InetAddress.getByName("11.0.0.1")))
    }

    @Test
    fun `slash0 matches all IPv4`() {
        val cidr = CidrMatcher.parse("0.0.0.0/0")!!
        assertTrue(cidr.contains(InetAddress.getByName("1.2.3.4")))
        assertTrue(cidr.contains(InetAddress.getByName("255.255.255.255")))
    }

    @Test
    fun `v4 and v6 do not cross-match`() {
        val v4 = CidrMatcher.parse("0.0.0.0/0")!!
        val v6Addr = InetAddress.getByName("::1")
        assertFalse(v4.contains(v6Addr))
    }

    @Test
    fun `parses IPv6 with prefix`() {
        val cidr = CidrMatcher.parse("2001:db8::/32")!!
        assertEquals(32, cidr.prefix)
        assertTrue(cidr.contains(InetAddress.getByName("2001:db8::1")))
        assertTrue(cidr.contains(InetAddress.getByName("2001:db8:abcd::1")))
        assertFalse(cidr.contains(InetAddress.getByName("2001:db9::1")))
    }

    @Test
    fun `non-aligned prefix matches boundary`() {
        // /20 on 192.168.16.0 covers 192.168.16.0 – 192.168.31.255
        val cidr = CidrMatcher.parse("192.168.16.0/20")!!
        assertTrue(cidr.contains(InetAddress.getByName("192.168.16.0")))
        assertTrue(cidr.contains(InetAddress.getByName("192.168.31.255")))
        assertFalse(cidr.contains(InetAddress.getByName("192.168.15.255")))
        assertFalse(cidr.contains(InetAddress.getByName("192.168.32.0")))
    }
}
