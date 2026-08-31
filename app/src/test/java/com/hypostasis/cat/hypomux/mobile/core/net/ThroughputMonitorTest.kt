package com.hypostasis.cat.hypomux.mobile.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThroughputMonitorTest {

    @Test
    fun `tick computes bytes per second`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 1024, tx = 512)
        m.tick()
        val rate = m.rates.value["net-1"]
        assertEquals(1024L to 512L, rate)
    }

    @Test
    fun `tick resets window`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 100, tx = 0)
        m.tick()
        // Second tick with no new data → zero rate
        m.tick()
        val rate = m.rates.value["net-1"]
        assertEquals(0L to 0L, rate)
    }

    @Test
    fun `accumulates across multiple records`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 100, tx = 50)
        m.record("net-1", rx = 200, tx = 150)
        m.tick()
        val rate = m.rates.value["net-1"]
        assertEquals(300L to 200L, rate)
    }

    @Test
    fun `tracks multiple adapters independently`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 10, tx = 5)
        m.record("net-2", rx = 20, tx = 10)
        m.tick()
        assertEquals(10L to 5L, m.rates.value["net-1"])
        assertEquals(20L to 10L, m.rates.value["net-2"])
    }

    @Test
    fun `window scales with non-1000ms interval`() {
        val m = ThroughputMonitor(windowMillis = 500)
        m.record("net-1", rx = 500, tx = 0)
        m.tick()
        // 500 bytes in 500ms = 1000 bytes/sec
        val rate = m.rates.value["net-1"]
        assertEquals(1000L, rate?.first)
    }

    @Test
    fun `totals accumulate and are not reset by tick`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 100, tx = 50)
        m.tick()
        m.record("net-1", rx = 200, tx = 100)
        m.tick()
        val total = m.totals()["net-1"]
        assertEquals(300L to 150L, total)
    }

    @Test
    fun `zero-byte records do not create phantom counters`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 0, tx = 0)
        m.tick()
        // Window counters may exist but rates should be zero
        assertTrue(m.rates.value["net-1"]?.first == 0L || m.rates.value["net-1"] == null)
    }

    @Test
    fun `reset clears all state`() {
        val m = ThroughputMonitor(windowMillis = 1000)
        m.record("net-1", rx = 100, tx = 50)
        m.tick()
        m.reset()
        assertTrue(m.rates.value.isEmpty())
        assertTrue(m.totals().isEmpty())
    }
}
