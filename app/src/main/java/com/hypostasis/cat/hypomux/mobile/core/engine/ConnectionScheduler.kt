package com.hypostasis.cat.hypomux.mobile.core.engine

import com.hypostasis.cat.hypomux.mobile.core.model.AdapterType
import com.hypostasis.cat.hypomux.mobile.core.model.RouteAction
import com.hypostasis.cat.hypomux.mobile.core.net.BoundNetwork
import com.hypostasis.cat.hypomux.mobile.core.net.NetworkBinder
import com.hypostasis.cat.hypomux.mobile.core.net.isProbablyUsable
import com.hypostasis.cat.hypomux.mobile.core.routing.RuleMatcher
import com.hypostasis.cat.hypomux.mobile.core.routing.RouteDecision
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Schedules each new connection onto a physical [BoundNetwork].
 *
 * This is the Android analog of HypoMux desktop's "per-connection NIC selection":
 * desktop binds sockets to a source address + interface index, mobile binds the
 * socket to a chosen [android.net.Network] via [NetworkBinder.bindSocket].
 *
 * Selection policy for [RouteAction.AGGREGATE] is least-active-connections with
 * a round-robin tiebreak, which spreads concurrent downloads across links the
 * same way desktop distributes multi-connection tasks (IDM, Steam, etc.).
 */
class ConnectionScheduler(
    private val binder: NetworkBinder,
    private val matcher: RuleMatcher,
) {
    /** Network ids the user has opted into the aggregation pool. */
    private val _pool = MutableStateFlow<Set<String>>(emptySet())
    val pool = _pool.asStateFlow()

    /** Network ids flagged unhealthy by the probe; excluded from selection. */
    private val _blocked = MutableStateFlow<Set<String>>(emptySet())
    val blocked = _blocked.asStateFlow()

    private val active = ConcurrentHashMap<String, AtomicInteger>()
    private val rr = AtomicInteger(0)

    fun setPool(ids: Set<String>) {
        _pool.value = ids.toSet()
        active.keys.retainAll(ids)
    }

    fun setBlocked(ids: Set<String>) {
        _blocked.value = ids.toSet()
    }

    fun activeConnections(adapterId: String): Int = active[adapterId]?.get() ?: 0

    fun snapshotCounts(): Map<String, Int> = active.mapValues { it.value.get() }

    /**
     * Decide which [BoundNetwork] (if any) a new connection should be bound to.
     *
     * Returns:
 * - a network to bind to (for AGGREGATE / PREFERRED_ADAPTER), or
 * - null when the connection should go direct (default route, no binding).
     */
    fun select(
        host: String?,
        destinationIp: InetAddress?,
        appPackage: String?,
    ): Pair<BoundNetwork?, RouteDecision> {
        val decision = matcher.match(host, destinationIp, appPackage)
        val network = when (decision.action) {
            RouteAction.DIRECT -> null
            RouteAction.PREFERRED_ADAPTER -> {
                decision.preferredAdapterId?.let { binder.find(it) }
                    ?: selectFromPool()
            }
            RouteAction.AGGREGATE -> selectFromPool()
        }
        if (network != null) {
            active.computeIfAbsent(binder.networkId(network.network)) { AtomicInteger() }
                .incrementAndGet()
        }
        return network to decision
    }

    fun release(network: BoundNetwork?) {
        if (network == null) return
        val id = binder.networkId(network.network)
        active[id]?.let { if (it.decrementAndGet() < 0) it.set(0) }
    }

    /**
     * Least-connections selection across the healthy, aggregated pool, with a
     * round-robin tiebreak so equally-loaded adapters still alternate.
     */
    private fun selectFromPool(): BoundNetwork? {
        val pool = _pool.value
        val blocked = _blocked.value
        val candidates = binder.networks.value.filter {
            binder.networkId(it.network) in pool &&
                binder.networkId(it.network) !in blocked &&
                it.isProbablyUsable()
        }
        if (candidates.isEmpty()) return null
        // Prefer cellular + wifi both present; otherwise whatever is usable.
        val sorted = candidates.sortedWith(
            compareBy<BoundNetwork> { active[binder.networkId(it.network)]?.get() ?: 0 }
                .thenBy { typeOrder(it.type) }
                .thenBy { rr.getAndIncrement() and Int.MAX_VALUE }
        )
        return sorted.first()
    }

    private fun typeOrder(type: AdapterType): Int = when (type) {
        AdapterType.WIFI -> 0
        AdapterType.ETHERNET -> 1
        AdapterType.CELLULAR -> 2
        AdapterType.UNKNOWN -> 3
    }

    fun reset() {
        active.clear()
        rr.set(0)
        _pool.update { emptySet() }
        _blocked.update { emptySet() }
    }
}
