package com.hypostasis.cat.hypomux.mobile.di

import android.content.Context
import com.hypostasis.cat.hypomux.mobile.core.engine.AggregationEngine
import com.hypostasis.cat.hypomux.mobile.core.engine.ConnectionScheduler
import com.hypostasis.cat.hypomux.mobile.core.net.NetworkBinder
import com.hypostasis.cat.hypomux.mobile.core.net.ThroughputMonitor
import com.hypostasis.cat.hypomux.mobile.core.proxy.HttpProxyServer
import com.hypostasis.cat.hypomux.mobile.core.proxy.Socks5Server
import com.hypostasis.cat.hypomux.mobile.core.routing.RuleMatcher
import com.hypostasis.cat.hypomux.mobile.core.vpn.NoOpTunStack
import com.hypostasis.cat.hypomux.mobile.core.vpn.TunStack
import com.hypostasis.cat.hypomux.mobile.data.RoutingRuleStore
import com.hypostasis.cat.hypomux.mobile.data.SettingsStore

/**
 * Manual service locator. Avoids a DI framework to keep the dependency surface
 * small. Everything is a singleton scoped to the application process.
 */
class AppContainer(private val context: Context) {

    val settingsStore = SettingsStore(context)
    val routingRuleStore = RoutingRuleStore(context)

    val binder = NetworkBinder(context)
    val monitor = ThroughputMonitor()

    val matcher = RuleMatcher { routingRuleStore.snapshot() }

    val scheduler = ConnectionScheduler(binder, matcher)

    val socks5 = Socks5Server(
        port = com.hypostasis.cat.hypomux.mobile.core.model.ProxyPorts.SOCKS5,
        binder = binder,
        scheduler = scheduler,
        monitor = monitor,
        onConnect = { /* wired below */ },
        onClose = { /* wired below */ },
    )

    val http = HttpProxyServer(
        port = com.hypostasis.cat.hypomux.mobile.core.model.ProxyPorts.HTTP,
        binder = binder,
        scheduler = scheduler,
        monitor = monitor,
        onConnect = { /* wired below */ },
        onClose = { /* wired below */ },
    )

    val engine = AggregationEngine(binder, scheduler, monitor, socks5, http)

    /** Production tun stack; default is the DNS-forwarding NoOp stack. */
    val tunStackFactory: (AggregationEngine) -> TunStack = { NoOpTunStack() }

    /** Flipped by EngineService when the user picks VPN capture mode. */
    @Volatile var vpnCaptureRequested: Boolean = false

    init {
        // Re-bind the proxy callbacks now that the engine exists.
        val cb = Socks5Callbacks(engine)
        socks5.rewireCallbacks(cb::onConnect, cb::onClose)
        http.rewireCallbacks(cb::onConnect, cb::onClose)
    }
}

/** Small holder so the proxy servers can call back into the engine. */
private class Socks5Callbacks(private val engine: AggregationEngine) {
    fun onConnect(c: Socks5Server.Conn) = engine.onConnOpen(c)
    fun onClose(c: Socks5Server.Conn) = engine.onConnClose(c)
}
