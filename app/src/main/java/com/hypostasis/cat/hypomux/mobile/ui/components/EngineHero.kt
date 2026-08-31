package com.hypostasis.cat.hypomux.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode
import com.hypostasis.cat.hypomux.mobile.ui.util.formatBytesPerSecond

/**
 * The hero card at the top of Home. Surfaces current throughput, the running
 * status badge, the mode selector (system proxy vs VPN capture) and the
 * start/stop control. Mirrors HypoMux desktop's EngineHero component.
 */
@Composable
fun EngineHero(
    running: Boolean,
    mode: EngineMode,
    downBps: Long,
    upBps: Long,
    activeConnections: Int,
    aggregatedCount: Int,
    onModeChange: (EngineMode) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brush = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
        )
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(brush)
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("HypoMux", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                StatusBadge(running = running)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (running) "聚合引擎运行中 · $aggregatedCount 张网卡" else "已停止 · 选择模式并启动",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ThroughputMetric("下行", formatBytesPerSecond(downBps))
                ThroughputMetric("上行", formatBytesPerSecond(upBps))
                ThroughputMetric("连接", activeConnections.toString())
            }
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == EngineMode.PROXY,
                    onClick = { onModeChange(EngineMode.PROXY) },
                    label = { Text("系统代理") },
                )
                FilterChip(
                    selected = mode == EngineMode.VPN_CAPTURE,
                    onClick = { onModeChange(EngineMode.VPN_CAPTURE) },
                    label = { Text("虚拟网卡") },
                )
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimary,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    if (running) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                )
                Spacer(Modifier.width(8.dp))
                Text(if (running) "停止聚合" else "启动聚合", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ThroughputMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
        Text(value, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
    }
}
