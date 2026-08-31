package com.hypostasis.cat.hypomux.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypostasis.cat.hypomux.mobile.core.model.NetworkHandle
import com.hypostasis.cat.hypomux.mobile.ui.components.AdapterRow
import com.hypostasis.cat.hypomux.mobile.ui.components.SectionHeader
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel
import com.hypostasis.cat.hypomux.mobile.ui.util.adapterTypeLabel

@Composable
fun AdaptersScreen(
    viewModel: EngineViewModel,
    contentPadding: PaddingValues,
) {
    val adapters by viewModel.adapters.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = "可用网卡",
                trailing = {
                    IconButton(onClick = { viewModel.rescanNow() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新网卡")
                    }
                }
            )
        }
        if (adapters.isEmpty()) {
            item { EmptyHint("未检测到可用网卡。\n\n请同时连接 Wi-Fi 与蜂窝网络（可开启手机热点 + Wi-Fi），然后点击右上角刷新。") }
        } else {
            items(adapters, key = { it.id }) { adapter ->
                AdapterDetailCard(adapter) { viewModel.toggleAdapter(adapter.id, it) }
            }
        }
    }
}

@Composable
private fun AdapterDetailCard(adapter: NetworkHandle, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdapterRow(adapter = adapter, onToggle = onToggle)
            DetailRow("类型", adapterTypeLabel(adapter.type))
            DetailRow("IP 地址", adapter.ipAddresses.joinToString(", ").ifEmpty { "—" })
            DetailRow("网关", adapter.gateway ?: "—")
            DetailRow("DNS", adapter.dnsServers.joinToString(", ").ifEmpty { "—"})
            DetailRow("活动连接", adapter.activeConnections.toString())
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
    }
}
