package com.hypostasis.cat.hypomux.mobile.core.model

import kotlinx.serialization.Serializable

/**
 * Kind of physical link a [NetworkHandle] is bound to.
 * Mirrors HypoMux desktop's adapter classification.
 */
enum class AdapterType { WIFI, CELLULAR, ETHERNET, UNKNOWN }

/**
 * How a matched routing rule should dispatch the connection.
 */
enum class RouteAction { AGGREGATE, DIRECT, PREFERRED_ADAPTER }

/**
 * Which capture/interception mode the engine runs in.
 * - [PROXY]      : local SOCKS5/HTTP server, apps opt in. Analog of desktop "系统代理".
 * - [VPN_CAPTURE] : VpnService captures device-wide traffic. Analog of desktop "虚拟网卡/TUN".
 */
enum class EngineMode { PROXY, VPN_CAPTURE }

/**
 * High-level lifecycle state of the aggregation engine.
 */
enum class EngineStatus { STOPPED, STARTING, RUNNING, STOPPING, ERROR }

/**
 * Identifier for an Android [android.net.Network] plus the metadata we surface in the UI.
 * `network` is null for snapshots that have been detached from the live system.
 */
data class NetworkHandle(
    val id: String,
    val type: AdapterType,
    val displayName: String,
    val available: Boolean,
    val aggregated: Boolean,
    val upstreamBytesPerSecond: Long,
    val downstreamBytesPerSecond: Long,
    val activeConnections: Int,
    val ipAddresses: List<String>,
    val gateway: String?,
    val dnsServers: List<String>,
    val healthOk: Boolean,
    val healthNote: String?,
)

/**
 * A live aggregation connection observed by the engine.
 */
data class ConnectionInfo(
    val id: Long,
    val protocol: String,
    val sourceApp: String?,
    val destination: String,
    val destinationPort: Int,
    val adapterId: String?,
    val adapterType: AdapterType?,
    val action: RouteAction,
    val rxBytes: Long,
    val txBytes: Long,
    val openedAtMillis: Long,
    val closedAtMillis: Long?,
)

/**
 * A user-defined routing rule. Matches by domain suffix, destination CIDR, or
 * source app package, and applies a [RouteAction].
 */
@Serializable
data class RoutingRule(
    val id: String,
    val name: String,
    val matchType: MatchType,
    val pattern: String,
    val action: RouteAction,
    val preferredAdapterId: String? = null,
    val enabled: Boolean = true,
    val priority: Int = 0,
) {
    enum class MatchType { DOMAIN_SUFFIX, CIDR, APP_PACKAGE }
}

/**
 * Aggregated throughput across the whole adapter pool.
 */
data class AggregateThroughput(
    val downstreamBytesPerSecond: Long,
    val upstreamBytesPerSecond: Long,
    val activeConnections: Int,
    val aggregatedAdapterCount: Int,
)

/**
 * Port pair exposed by the local proxy core. Matches HypoMux desktop's
 * SOCKS5 10800 / HTTP 10801 convention.
 */
object ProxyPorts {
    const val SOCKS5 = 10800
    const val HTTP = 10801
}
