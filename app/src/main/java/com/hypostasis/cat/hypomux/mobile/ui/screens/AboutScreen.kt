package com.hypostasis.cat.hypomux.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun AboutScreen(contentPadding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(contentPadding)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("关于 HypoMux", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        AboutCard("版本") {
            Text("HypoMux Mobile 0.1.0", style = MaterialTheme.typography.bodyMedium)
            Text("对应桌面端架构：Go + Wails + React（本移动端为全新 Kotlin/Compose 实现）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AboutCard("这是什么") {
            Text(
                "HypoMux 是面向多网卡聚合与分流的工具。桌面版通过 Wintun/WFP/Windows 服务在 Windows 上聚合有线、Wi-Fi、手机热点等多条链路。\n\n" +
                    "移动端没有 WFP/Wintun，因此采用 Android 的 VpnService 与 Network 绑定能力实现等效的「连接级负载分配」：本地 SOCKS5/HTTP 代理按连接选择出口网卡，或通过 VpnService 接管全网流量。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        AboutCard("两种模式") {
            Text("• 系统代理：本地 SOCKS5(10800) / HTTP(10801)，应用按需接入。", style = MaterialTheme.typography.bodyMedium)
            Text("• 虚拟网卡：VpnService 接管设备流量，转发到聚合核心。", style = MaterialTheme.typography.bodyMedium)
            Text("虚拟网卡模式的全 TCP 重组依赖可插拔 TunStack（生产建议集成 sing-box for Android），与桌面端使用 sing-box.exe 一致。", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AboutCard("边界与免责") {
            Text(
                "聚合是连接级负载分配，不会让单条连接突破其链路速度，也不会把多条线路变成单 IP 链路聚合。\n仅可在本人拥有或已获授权的设备与网络上使用。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        AboutCard("开源协议") {
            Text("AGPL-3.0", style = MaterialTheme.typography.bodyMedium)
            Text("上游项目：github.com/Hypostasis-Cat/HypoMux", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
