package com.hypostasis.cat.hypomux.mobile.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.DeviceHub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stream
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME("home", "首页", Icons.Outlined.Speed),
    ADAPTERS("adapters", "网卡", Icons.Outlined.DeviceHub),
    ROUTING("routing", "分流", Icons.AutoMirrored.Outlined.AltRoute),
    CONNECTIONS("connections", "连接", Icons.Outlined.Stream),
    SETTINGS("settings", "设置", Icons.Outlined.Settings),
}

val topLevelRoutes = TopLevelDestination.entries.map { it.route }
