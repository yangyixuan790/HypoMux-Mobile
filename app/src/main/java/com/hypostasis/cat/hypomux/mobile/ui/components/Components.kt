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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hypostasis.cat.hypomux.mobile.core.model.NetworkHandle
import com.hypostasis.cat.hypomux.mobile.ui.util.adapterTypeLabel
import com.hypostasis.cat.hypomux.mobile.ui.util.formatBytesPerSecond

/** Compact throughput pill, e.g. "↓ 12.3 MB/s · ↑ 240 KB/s". */
@Composable
fun ThroughputChip(
    down: Long,
    up: Long,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text("↓ ${formatBytesPerSecond(down)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("·", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("↑ ${formatBytesPerSecond(up)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
fun StatusBadge(running: Boolean, modifier: Modifier = Modifier) {
    val (color, text, icon) = if (running) Triple(
        Color(0xFF1B8E3F), "运行中", Icons.Outlined.CheckCircle
    ) else Triple(MaterialTheme.colorScheme.outline, "已停止", Icons.Outlined.PauseCircle)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HealthBadge(ok: Boolean, note: String?, modifier: Modifier = Modifier) {
    val color = if (ok) Color(0xFF1B8E3F) else HypoRed
    val icon = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline
    val text = if (ok) "健康" else note ?: "异常"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

private val HypoRed: Color = Color(0xFFE8484C)

/** Section header used across screens. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        trailing?.invoke()
    }
}

/** Adapter row used on Adapters + Home screens. */
@Composable
fun AdapterRow(
    adapter: NetworkHandle,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdapterTypeIcon(adapter)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(adapter.displayName, style = MaterialTheme.typography.titleMedium)
                    Text("${adapterTypeLabel(adapter.type)} · ${adapter.activeConnections} 连接",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = adapter.aggregated, onCheckedChange = onToggle)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                ThroughputChip(adapter.downstreamBytesPerSecond, adapter.upstreamBytesPerSecond)
                HealthBadge(adapter.healthOk, adapter.healthNote)
            }
        }
    }
}

@Composable
private fun AdapterTypeIcon(adapter: NetworkHandle) {
    val (bg, fg) = when (adapter.type) {
        com.hypostasis.cat.hypomux.mobile.core.model.AdapterType.WIFI -> Color(0xFF0066CC) to Color.White
        com.hypostasis.cat.hypomux.mobile.core.model.AdapterType.CELLULAR -> Color(0xFF00897B) to Color.White
        com.hypostasis.cat.hypomux.mobile.core.model.AdapterType.ETHERNET -> Color(0xFF5C2D91) to Color.White
        com.hypostasis.cat.hypomux.mobile.core.model.AdapterType.UNKNOWN -> Color(0xFF5F6368) to Color.White
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(adapterTypeLabel(adapter.type).first().toString(), color = fg, fontWeight = FontWeight.Bold)
    }
}
