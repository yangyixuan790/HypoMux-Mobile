package com.hypostasis.cat.hypomux.mobile.ui.util

import com.hypostasis.cat.hypomux.mobile.core.model.AdapterType
import com.hypostasis.cat.hypomux.mobile.core.model.RouteAction

fun formatBytesPerSecond(bytesPerSecond: Long): String {
    val bps = bytesPerSecond.coerceAtLeast(0)
    return when {
        bps >= 1_000_000 -> "%.2f MB/s".format(bps / 1_000_000.0)
        bps >= 1_000 -> "%.1f KB/s".format(bps / 1_000.0)
        else -> "$bps B/s"
    }
}

fun formatBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0)
    return when {
        b >= 1_073_741_824 -> "%.2f GB".format(b / 1_073_741_824.0)
        b >= 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
        b >= 1024 -> "%.1f KB".format(b / 1024.0)
        else -> "$b B"
    }
}

fun adapterTypeLabel(type: AdapterType): String = when (type) {
    AdapterType.WIFI -> "Wi-Fi"
    AdapterType.CELLULAR -> "蜂窝"
    AdapterType.ETHERNET -> "以太网"
    AdapterType.UNKNOWN -> "未知"
}

fun routeActionLabel(action: RouteAction): String = when (action) {
    RouteAction.AGGREGATE -> "聚合"
    RouteAction.DIRECT -> "直连"
    RouteAction.PREFERRED_ADAPTER -> "指定网卡"
}
