package com.hypostasis.cat.hypomux.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypostasis.cat.hypomux.mobile.core.model.ConnectionInfo
import com.hypostasis.cat.hypomux.mobile.ui.components.SectionHeader
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel
import com.hypostasis.cat.hypomux.mobile.ui.util.adapterTypeLabel
import com.hypostasis.cat.hypomux.mobile.ui.util.formatBytes
import com.hypostasis.cat.hypomux.mobile.ui.util.routeActionLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConnectionsScreen(
    viewModel: EngineViewModel,
    contentPadding: PaddingValues,
) {
    val connections by viewModel.connections.collectAsStateWithLifecycle()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionHeader(title = "活动连接") }
        if (connections.isEmpty()) {
            item { EmptyHint("暂无活动连接。\n启动聚合后，通过本地代理或虚拟网卡产生的连接会显示在此。") }
        } else {
            items(connections, key = { it.id }) { conn ->
                ConnectionCard(conn, timeFmt)
            }
        }
    }
}

@Composable
private fun ConnectionCard(conn: ConnectionInfo, timeFmt: SimpleDateFormat) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conn.destination,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(":${conn.destinationPort}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoPair("协议", conn.protocol)
                InfoPair("动作", routeActionLabel(conn.action))
                val adapterLabel = conn.adapterType?.let { adapterTypeLabel(it) }
                    ?: (conn.adapterId ?: "直连")
                InfoPair("出口", adapterLabel)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                InfoPair("接收", formatBytes(conn.rxBytes))
                InfoPair("发送", formatBytes(conn.txBytes))
                InfoPair("开始", timeFmt.format(Date(conn.openedAtMillis)))
            }
        }
    }
}

@Composable
private fun InfoPair(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}
