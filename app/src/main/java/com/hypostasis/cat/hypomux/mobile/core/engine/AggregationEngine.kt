package com.hypostasis.cat.hypomux.mobile.core.engine

import com.hypostasis.cat.hypomux.mobile.core.model.AggregateThroughput
import com.hypostasis.cat.hypomux.mobile.core.model.ConnectionInfo
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode
import com.hypostasis.cat.hypomux.mobile.core.model.EngineStatus
import com.hypostasis.cat.hypomux.mobile.core.model.NetworkHandle
import com.hypostasis.cat.hypomux.mobile.core.net.NetworkBinder
import com.hypostasis.cat.hypomux.mobile.core.net.ThroughputMonitor
import com.hypostasis.cat.hypomux.mobile.core.proxy.HttpProxyServer
import com.hypostasis.cat.hypomux.mobile.core.proxy.Socks5Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Ties the network binder, scheduler, throughput monitor and local proxy
 * servers together into one aggregation engine. This is the mobile analog of
 * HypoMux desktop's `hypomux-engine` core, minus the Windows-specific TUN/WFP
 * pieces (those map to [com.hypostasis.cat.hypomux.mobile.core.vpn.HypoMuxVpnService]).
 */
class AggregationEngine(
    val binder: NetworkBinder,
    val scheduler: ConnectionScheduler,
    val monitor: ThroughputMonitor,
    private val socks5: Socks5Server,
    private val http: HttpProxyServer,
) {
    private val _status = MutableStateFlow(EngineStatus.STOPPED)
    val status = _status.asStateFlow()

    private val _mode = MutableStateFlow(EngineMode.PROXY)
    val mode = _mode.asStateFlow()

    private val _adapters = MutableStateFlow<List<NetworkHandle>>(emptyList())
    val adapters = _adapters.asStateFlow()

    private val _throughput = MutableStateFlow(AggregateThroughput(0, 0, 0, 0))
    val throughput = _throughput.asStateFlow()

    private val _connections = MutableStateFlow<List<ConnectionInfo>>(emptyList())
    val connections = _connections.asStateFlow()

    private val activeConns = ConcurrentHashMap<Long, ConnectionInfo>()
    private val perAdapterConns = ConcurrentHashMap<String, Int>()
    private var tickJob: Job? = null
    private var scope: CoroutineScope? = null

    val isRunning: Boolean get() = _status.value == EngineStatus.RUNNING

    /**
     * Start the engine. In [EngineMode.PROXY] the local SOCKS5/HTTP servers run
     * and apps opt in by pointing at them. In [EngineMode.VPN_CAPTURE] the
     * proxy core still runs (the VpnService feeds it), plus capture is requested
     * by the caller via [EngineService].
     */
    fun start(mode: EngineMode) {
        if (_status.value == EngineStatus.RUNNING) return
        _status.value = EngineStatus.STARTING
        _mode.value = mode
        scope = CoroutineScope(Dispatchers.Default)
        binder.start()
        runCatching { socks5.start() }.onFailure { _status.value = EngineStatus.ERROR; return }
        runCatching { http.start() }.onFailure {
            runCatching { socks5.stop() }; _status.value = EngineStatus.ERROR; return
        }
        _status.value = EngineStatus.RUNNING
        startTicker()
    }

    fun stop() {
        if (_status.value == EngineStatus.STOPPED) return
        _status.value = EngineStatus.STOPPING
        tickJob?.cancel()
        runCatching { socks5.stop() }
        runCatching { http.stop() }
        binder.stop()
        monitor.reset()
        scheduler.reset()
        activeConns.clear()
        perAdapterConns.clear()
        _connections.value = emptyList()
        _adapters.value = emptyList()
        _throughput.value = AggregateThroughput(0, 0, 0, 0)
        _status.value = EngineStatus.STOPPED
    }

    fun setAggregatedPool(ids: Set<String>) {
        scheduler.setPool(ids)
    }

    fun setBlocked(ids: Set<String>) {
        scheduler.setBlocked(ids)
    }

    private fun startTicker() {
        val s = scope ?: return
        tickJob = s.launch {
            while (true) {
                delay(1000)
                monitor.tick()
                binder.rescan()
                publishSnapshot()
            }
        }
    }

    /** Force an immediate snapshot publish (used on manual refresh). */
    fun refreshSnapshot() {
        if (_status.value == EngineStatus.RUNNING) publishSnapshot()
    }

    private fun publishSnapshot() {
        val counts = scheduler.snapshotCounts()
        val rates = monitor.rates.value
        val health = emptyMap<String, Pair<Boolean, String?>>()
        _adapters.value = binder.snapshot(
            aggregatedIds = scheduler.pool.value,
            throughput = rates,
            activeConns = counts,
            health = health,
        )
        val totalDown = rates.values.sumOf { it.second }
        val totalUp = rates.values.sumOf { it.first }
        _throughput.value = AggregateThroughput(
            downstreamBytesPerSecond = totalDown,
            upstreamBytesPerSecond = totalUp,
            activeConnections = activeConns.size,
            aggregatedAdapterCount = _adapters.value.count { it.aggregated },
        )
    }

    // ---- connection bookkeeping called by the proxy servers ----
    internal fun onConnOpen(c: Socks5Server.Conn) {
        val info = ConnectionInfo(
            id = c.id,
            protocol = "TCP",
            sourceApp = c.appPackage,
            destination = c.host ?: "unknown",
            destinationPort = c.port,
            adapterId = c.adapterId,
            adapterType = _adapters.value.firstOrNull { it.id == c.adapterId }?.type,
            action = runCatching { com.hypostasis.cat.hypomux.mobile.core.model.RouteAction.valueOf(c.actionName) }
                .getOrDefault(com.hypostasis.cat.hypomux.mobile.core.model.RouteAction.AGGREGATE),
            rxBytes = 0,
            txBytes = 0,
            openedAtMillis = System.currentTimeMillis(),
            closedAtMillis = null,
        )
        activeConns[c.id] = info
        c.adapterId?.let { perAdapterConns[it] = (perAdapterConns[it] ?: 0) + 1 }
        _connections.value = activeConns.values.sortedByDescending { it.openedAtMillis }.take(200)
    }

    internal fun onConnClose(c: Socks5Server.Conn) {
        val info = activeConns.remove(c.id)
        if (info != null) {
            c.adapterId?.let {
                val n = (perAdapterConns[it] ?: 1) - 1
                perAdapterConns[it] = n.coerceAtLeast(0)
            }
            _connections.value = activeConns.values.sortedByDescending { it.openedAtMillis }.take(200)
        }
    }
}
