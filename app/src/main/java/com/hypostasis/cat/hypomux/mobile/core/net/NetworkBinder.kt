package com.hypostasis.cat.hypomux.mobile.core.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.RouteInfo
import android.util.Log
import com.hypostasis.cat.hypomux.mobile.core.model.AdapterType
import com.hypostasis.cat.hypomux.mobile.core.model.NetworkHandle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import java.net.InetAddress
import java.net.Socket

/**
 * Wraps [ConnectivityManager] to enumerate active Android [Network]s and bind
 * outbound sockets to a specific one. This is the Android analog of HypoMux
 * desktop's source-address binding + `IP_UNICAST_IF`: instead of binding to a
 * source IP, we ask the platform to route a socket through a chosen [Network].
 *
 * Requires API 23+ (we run on 24+). [Network.bindSocket] is the primitive that
 * makes per-connection NIC selection possible on Android.
 */
class NetworkBinder(private val context: Context) {

    private val cm: ConnectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networks = MutableStateFlow<List<BoundNetwork>>(emptyList())
    val networks = _networks.asStateFlow()

    private val _defaultNetwork = MutableStateFlow<Network?>(cm.activeNetwork)
    val defaultNetwork = _defaultNetwork.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = rescan()
        override fun onLost(network: Network) = rescan()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = rescan()
        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = rescan()
    }

    fun start() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
        rescan()
    }

    fun stop() {
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    /**
     * Snapshot every currently-available network that carries internet and is
     * a transport we can aggregate over (Wi-Fi, Cellular, Ethernet).
     */
    fun rescan() {
        val list = mutableListOf<BoundNetwork>()
        for (network in cm.allNetworks) {
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                // Skip unvalidated networks so we don't pin connections to dead links,
                // mirroring desktop's preflight adapter checks.
                continue
            }
            val type = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> AdapterType.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> AdapterType.CELLULAR
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> AdapterType.ETHERNET
                else -> AdapterType.UNKNOWN
            }
            if (type == AdapterType.UNKNOWN) continue
            val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
            list += BoundNetwork(
                network = network,
                type = type,
                displayName = displayNameFor(type, lp),
                linkProperties = lp,
                downlink = caps.linkDownstreamBandwidthKbps,
                uplink = caps.linkUpstreamBandwidthKbps,
            )
        }
        _networks.value = list
        _defaultNetwork.value = cm.activeNetwork
    }

    /**
     * Bind [socket] to [network] so its outgoing traffic egresses through that
     * specific physical link. Returns false if the platform refuses.
     */
    fun bindSocket(socket: Socket, network: Network): Boolean {
        return try {
            network.bindSocket(socket)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "bindSocket failed on $network: ${t.message}")
            false
        }
    }

    /** Overload for UDP datagram sockets (used by the DNS forwarder). */
    fun bindSocket(socket: java.net.DatagramSocket, network: Network): Boolean {
        return try {
            network.bindSocket(socket)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "bindSocket(Datagram) failed on $network: ${t.message}")
            false
        }
    }

    /**
     * Resolve a [Network] object to a stable string id used across the UI and rules.
     */
    fun networkId(network: Network): String = "net-${network.networkHandle}"

    fun find(id: String): BoundNetwork? = _networks.value.firstOrNull { networkId(it.network) == id }

    /**
     * Emit a snapshot of [NetworkHandle]s for the UI, annotated with the
     * caller-provided aggregation/throughput state.
     */
    fun snapshot(
        aggregatedIds: Set<String>,
        throughput: Map<String, Pair<Long, Long>>,
        activeConns: Map<String, Int>,
        health: Map<String, Pair<Boolean, String?>>,
    ): List<NetworkHandle> = _networks.value.map { bn ->
        val id = networkId(bn.network)
        NetworkHandle(
            id = id,
            type = bn.type,
            displayName = bn.displayName,
            available = true,
            aggregated = id in aggregatedIds,
            upstreamBytesPerSecond = throughput[id]?.first ?: 0L,
            downstreamBytesPerSecond = throughput[id]?.second ?: 0L,
            activeConnections = activeConns[id] ?: 0,
            ipAddresses = bn.linkProperties?.linkAddresses?.map { it.address.hostAddress ?: "" }
                ?: emptyList(),
            gateway = bn.linkProperties?.firstHopGateway()?.hostAddress,
            dnsServers = bn.linkProperties?.dnsServers?.map { it.hostAddress ?: "" } ?: emptyList(),
            healthOk = health[id]?.first ?: true,
            healthNote = health[id]?.second,
        )
    }

    private fun displayNameFor(type: AdapterType, lp: LinkProperties?): String {
        val iface = lp?.interfaceName
        return when (type) {
            AdapterType.WIFI -> iface?.let { "Wi-Fi · $it" } ?: "Wi-Fi"
            AdapterType.CELLULAR -> iface?.let { "蜂窝 · $it" } ?: "蜂窝数据"
            AdapterType.ETHERNET -> iface?.let { "以太网 · $it" } ?: "以太网"
            AdapterType.UNKNOWN -> iface ?: "未知网络"
        }
    }

    companion object {
        private const val TAG = "HypoMux/NetBinder"
    }
}

/**
 * A live [Network] plus the cached metadata we need without re-querying the platform.
 */
data class BoundNetwork(
    val network: Network,
    val type: AdapterType,
    val displayName: String,
    val linkProperties: LinkProperties?,
    val downlink: Int,
    val uplink: Int,
)

/** Naive reachability check used by the scheduler before selecting a network. */
fun BoundNetwork.isProbablyUsable(): Boolean = runCatching {
    val addr = linkProperties?.linkAddresses?.firstOrNull()?.address ?: return false
    !addr.isLoopbackAddress && !addr.isAnyLocalAddress
}.getOrDefault(false)

/**
 * Derives the first-hop gateway from [LinkProperties.getRoutes]. The public
 * Android SDK does not expose [LinkProperties.getGateway] directly, so we
 * inspect the default route (the [RouteInfo] with no destination, or the
 * broadest destination) and read its gateway.
 */
private fun LinkProperties.firstHopGateway(): InetAddress? =
    routes?.firstOrNull { it.gateway != null }?.gateway
