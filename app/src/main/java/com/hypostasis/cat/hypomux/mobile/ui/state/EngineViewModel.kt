package com.hypostasis.cat.hypomux.mobile.ui.state

import android.app.Application
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hypostasis.cat.hypomux.mobile.HypoMuxApplication
import com.hypostasis.cat.hypomux.mobile.core.engine.EngineService
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode
import com.hypostasis.cat.hypomux.mobile.core.model.NetworkHandle
import com.hypostasis.cat.hypomux.mobile.core.model.RoutingRule
import com.hypostasis.cat.hypomux.mobile.core.vpn.HypoMuxVpnService
import com.hypostasis.cat.hypomux.mobile.data.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EngineViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as HypoMuxApplication).container
    private val settings: SettingsStore = container.settingsStore

    val status = container.engine.status.stateIn(viewModelScope, SharingStarted.Eagerly, container.engine.status.value)
    val mode = container.engine.mode.stateIn(viewModelScope, SharingStarted.Eagerly, container.engine.mode.value)
    val adapters: StateFlow<List<NetworkHandle>> =
        container.engine.adapters.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val throughput = container.engine.throughput.stateIn(viewModelScope, SharingStarted.Eagerly, container.engine.throughput.value)
    val connections = container.engine.connections.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val rules = container.routingRuleStore.rules.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val darkTheme = settings.darkTheme.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val dynamicColor = settings.dynamicColor.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val aggregatedIds = settings.aggregatedAdapterIds.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val socks5Port = com.hypostasis.cat.hypomux.mobile.core.model.ProxyPorts.SOCKS5
    val httpPort = com.hypostasis.cat.hypomux.mobile.core.model.ProxyPorts.HTTP

    fun startProxyEngine() {
        val ctx = getApplication<Application>()
        ctx.startService(
            Intent(ctx, EngineService::class.java)
                .setAction(EngineService.ACTION_START)
                .putExtra(EngineService.EXTRA_MODE, EngineMode.PROXY.name)
        )
    }

    fun requestVpnConsent(): Intent? = VpnService.prepare(getApplication())

    fun startVpnEngine() {
        val ctx = getApplication<Application>()
        ctx.startService(
            Intent(ctx, EngineService::class.java)
                .setAction(EngineService.ACTION_START)
                .putExtra(EngineService.EXTRA_MODE, EngineMode.VPN_CAPTURE.name)
        )
        ctx.startService(Intent(ctx, HypoMuxVpnService::class.java).setAction(HypoMuxVpnService.ACTION_START))
    }

    fun stopEngine() {
        val ctx = getApplication<Application>()
        ctx.startService(Intent(ctx, HypoMuxVpnService::class.java).setAction(HypoMuxVpnService.ACTION_STOP))
        ctx.startService(Intent(ctx, EngineService::class.java).setAction(EngineService.ACTION_STOP))
    }

    fun setMode(mode: EngineMode) = viewModelScope.launch { settings.setEngineMode(mode) }

    /** Push the persisted aggregated adapter pool to the scheduler before start. */
    fun applyAggregatedPool(ids: Set<String>) = container.engine.setAggregatedPool(ids)

    fun toggleAdapter(id: String, enabled: Boolean) = viewModelScope.launch {
        val current = aggregatedIds.value.toMutableSet()
        if (enabled) current.add(id) else current.remove(id)
        settings.setAggregatedAdapterIds(current)
        container.engine.setAggregatedPool(current)
    }

    fun setBlocked(ids: Set<String>) = container.engine.setBlocked(ids)

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { settings.setDarkTheme(enabled) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settings.setDynamicColor(enabled) }

    fun upsertRule(rule: RoutingRule) = viewModelScope.launch { container.routingRuleStore.upsert(rule) }
    fun deleteRule(id: String) = viewModelScope.launch { container.routingRuleStore.delete(id) }
    fun toggleRule(id: String, enabled: Boolean) =
        viewModelScope.launch { container.routingRuleStore.setEnabled(id, enabled) }

    suspend fun snapshotAdapters(): List<NetworkHandle> = adapters.value

    /** Refresh the network scan immediately (used on Adapters screen pull/refresh). */
    fun rescanNow() {
        container.binder.rescan()
        container.engine.refreshSnapshot()
    }
}

/** UI-facing summary used by the Home hero card. */
data class EngineSummary(
    val running: Boolean,
    val mode: EngineMode,
    val aggregatedCount: Int,
    val downBytesPerSecond: Long,
    val upBytesPerSecond: Long,
    val activeConnections: Int,
)
