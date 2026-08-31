package com.hypostasis.cat.hypomux.mobile.core.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Counts bytes transferred per adapter and computes a rolling bytes/second rate.
 * The proxy core calls [record] for every upstream socket pump; the UI reads
 * [snapshot] on a tick.
 */
class ThroughputMonitor(private val windowMillis: Long = 1000L) {

    private val rxTotals = ConcurrentHashMap<String, AtomicLong>()
    private val txTotals = ConcurrentHashMap<String, AtomicLong>()
    private val rxWindow = ConcurrentHashMap<String, AtomicLong>()
    private val txWindow = ConcurrentHashMap<String, AtomicLong>()

    private val _rates = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    val rates = _rates.asStateFlow()

    fun record(adapterId: String, rx: Long, tx: Long) {
        if (rx > 0) {
            rxTotals.computeIfAbsent(adapterId) { AtomicLong() }.addAndGet(rx)
            rxWindow.computeIfAbsent(adapterId) { AtomicLong() }.addAndGet(rx)
        }
        if (tx > 0) {
            txTotals.computeIfAbsent(adapterId) { AtomicLong() }.addAndGet(tx)
            txWindow.computeIfAbsent(adapterId) { AtomicLong() }.addAndGet(tx)
        }
    }

    fun activeConnections(adapterId: String): Int = 0

    /**
     * Called on a periodic tick. Converts the accumulated window counters into
     * a bytes/second figure and resets the window.
     */
    fun tick() {
        val result = mutableMapOf<String, Pair<Long, Long>>()
        for (id in rxTotals.keys + txTotals.keys) {
            val rx = rxWindow[id]?.getAndSet(0) ?: 0
            val tx = txWindow[id]?.getAndSet(0) ?: 0
            val rxBps = (rx * 1000L / windowMillis).coerceAtLeast(0)
            val txBps = (tx * 1000L / windowMillis).coerceAtLeast(0)
            result[id] = rxBps to txBps
        }
        _rates.value = result
    }

    fun totals(): Map<String, Pair<Long, Long>> =
        rxTotals.mapValues { (it.value.get()) to (txTotals[it.key]?.get() ?: 0L) }

    fun reset() {
        rxTotals.clear(); txTotals.clear(); rxWindow.clear(); txWindow.clear()
        _rates.value = emptyMap()
    }
}
