package com.hypostasis.cat.hypomux.mobile.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode
import com.hypostasis.cat.hypomux.mobile.core.model.EngineStatus
import com.hypostasis.cat.hypomux.mobile.ui.components.AdapterRow
import com.hypostasis.cat.hypomux.mobile.ui.components.EngineHero
import com.hypostasis.cat.hypomux.mobile.ui.components.ProxyInfoBody
import com.hypostasis.cat.hypomux.mobile.ui.components.SectionHeader
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel

@Composable
fun HomeScreen(
    viewModel: EngineViewModel,
    onNavigateToAdapters: () -> Unit,
    contentPadding: PaddingValues,
) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val adapters by viewModel.adapters.collectAsStateWithLifecycle()
    val throughput by viewModel.throughput.collectAsStateWithLifecycle()
    val aggregatedIds by viewModel.aggregatedIds.collectAsStateWithLifecycle()

    val running = status == EngineStatus.RUNNING || status == EngineStatus.STARTING

    val vpnConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) viewModel.startVpnEngine()
    }

    fun onToggle() {
        if (running) {
            viewModel.stopEngine()
        } else {
            viewModel.applyAggregatedPool(aggregatedIds)
            if (mode == EngineMode.VPN_CAPTURE) {
                val prepare = viewModel.requestVpnConsent()
                if (prepare != null) vpnConsent.launch(prepare) else viewModel.startVpnEngine()
            } else {
                viewModel.startProxyEngine()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            EngineHero(
                running = running,
                mode = mode,
                downBps = throughput.downstreamBytesPerSecond,
                upBps = throughput.upstreamBytesPerSecond,
                activeConnections = throughput.activeConnections,
                aggregatedCount = throughput.aggregatedAdapterCount,
                onModeChange = viewModel::setMode,
                onToggle = ::onToggle,
            )
        }
        item {
            ProxyInfoBody(socks5Port = viewModel.socks5Port, httpPort = viewModel.httpPort)
        }
        item {
            SectionHeader(
                title = "网卡聚合池",
                trailing = {
                    Text(
                        "查看全部",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onNavigateToAdapters() },
                    )
                }
            )
        }
        val topAdapters = adapters.take(3)
        if (topAdapters.isEmpty()) {
            item { EmptyHint("未检测到可用网卡。请连接 Wi-Fi 与蜂窝网络后下拉刷新。") }
        } else {
            items(topAdapters, key = { it.id }) { adapter ->
                AdapterRow(adapter = adapter, onToggle = { viewModel.toggleAdapter(adapter.id, it) })
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
internal fun EmptyHint(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
