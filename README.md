# HypoMux Mobile

原生 Android 多网卡聚合与分流工具，灵感来源于桌面端 [HypoMux](https://github.com/Hypostasis-Cat/HypoMux)。

> ⚠️ **重要前提**：桌面端核心依赖 Wintun / WFP / Windows 系统服务，这些在 Android 上不存在，因此本移动端**不是**桌面端核心的移植，而是基于 Android 的 `VpnService` 与 `Network` 绑定能力**全新实现**的「连接级负载分配」工具，复用了桌面端的概念与两种模式。

## 它做什么

- **系统代理模式**：本地 SOCKS5(10800) / HTTP(10801) 服务，按连接选择出口网卡。支持代理的应用接入后即可参与多链路聚合——这是桌面端「系统代理模式」的 Android 对应物。
- **虚拟网卡模式**：通过 `VpnService` 接管设备流量并转发到聚合核心——桌面端「虚拟网卡 / TUN 模式」的对应物。
- **分流规则**：按域名后缀、目标 CIDR、应用包名指定 聚合 / 直连 / 指定网卡。
- **实时状态**：每张网卡的上下行速率、连接数、聚合吞吐，以及活动连接列表。

## 工作原理

```text
应用连接
   │
   ├─ 系统代理：SOCKS5 10800 · HTTP 10801（应用按需接入）
   └─ 虚拟网卡：VpnService + TunStack 接管全网流量
                         │
                  AggregationEngine（本地代理核心）
                         │
              ConnectionScheduler 按连接选择出口
               ┌─────────┼─────────┐
            Wi-Fi      蜂窝      以太网
               └─────────┴─────────┘
                     合并吞吐
```

Android 没有 WFP/源地址绑定，取而代之的是用 [`Network.bindSocket()`](https://developer.android.com/reference/android/net/Network#bindSocket(java.net.Socket)) 把上游套接字固定到选定的 `Network`，从而让不同连接走不同物理链路——这与桌面端「源地址绑定 + `IP_UNICAST_IF`」是同一思路的 Android 实现。

## 模块结构

```
mobile/
├── app/src/main/java/com/hypostasis/cat/hypomux/mobile/
│   ├── core/
│   │   ├── model/        # 领域类型：NetworkHandle / RoutingRule / EngineMode ...
│   │   ├── net/           # NetworkBinder / ThroughputMonitor
│   │   ├── engine/        # AggregationEngine / ConnectionScheduler / EngineService
│   │   ├── proxy/        # Socks5Server / HttpProxyServer / Pump
│   │   ├── routing/       # RuleMatcher / CidrMatcher
│   │   └── vpn/           # HypoMuxVpnService / TunStack / PacketParser / DnsForwarder
│   ├── data/              # SettingsStore(DataStore) / RoutingRuleStore(JSON)
│   ├── di/                # AppContainer（轻量服务定位）
│   └── ui/                # theme / navigation / components / screens / state
└── app/src/test/         # 纯 JVM 单元测试：CidrMatcher / RuleMatcher / ThroughputMonitor
```

## 两种模式

| 模式 | 覆盖范围 | 实现方式 | 推荐场景 |
| --- | --- | --- | --- |
| 系统代理 | 主动配置代理的应用 | 本地 SOCKS5/HTTP + `Network.bindSocket` | 浏览器、支持代理的下载器 |
| 虚拟网卡 | 设备全网流量 | `VpnService` + 可插拔 `TunStack` | 全局接管、复杂分流 |

### 关于虚拟网卡模式的 TCP

`VpnService` 投递的是原始 IP 报文。TCP 需要序号、重传、拥塞控制与 NAT 表，重新实现一个正确且高性能的 用户态 TCP 栈 工作量巨大。**桌面端同样不自己实现 TCP 栈——它把 TUN 交给 `sing-box.exe`**。本移动端沿用同一思路：`TunStack` 是一个 SPI，默认实现 `NoOpTunStack` 只处理 UDP/53 DNS 转发；生产环境应在此接入 **sing-box for Android**（或其他用户态 TCP 栈），与桌面端使用 sing-box 完全一致。

> 因此虚拟网卡模式目前是 **可启动、可建立 TUN、可转发 DNS** 的骨架，但全 TCP 重组需要接入 `TunStack` 实现后才能完整工作。系统代理模式则是完整可用的。

## 构建与运行

环境要求：Android Studio（或 JDK 17 + Android SDK 35 + Gradle 8.9）。

```bash
cd mobile
# 首次需在 local.properties 配置 sdk.dir=<你的 Android SDK 路径>
./gradlew :app:assembleDebug
# 安装到已连接的设备
adb install app/build/outputs/apk/debug/app-debug.apk
```

### 使用步骤

1. 同时连接至少两条网络，例如 Wi-Fi + 蜂窝（可开启热点 + Wi-Fi）。
2. 打开 HypoMux，在「网卡」页刷新并勾选要加入聚合池的网卡。
3. 选择「系统代理」或「虚拟网卡」模式，启动聚合。
4. 系统代理模式：在支持代理的应用中填入 `127.0.0.1:10800`（SOCKS5）或 `127.0.0.1:10801`（HTTP）。
5. 虚拟网卡模式：首次启动会请求 Android VPN 授权，授权后即可接管全网流量（TCP 需接入 TunStack 实现，见上）。
6. 使用完毕后停止聚合，系统会自动释放相关资源。

## 技术边界与免责

- 聚合是**连接级负载分配**，不会让单条 TCP 连接突破其链路速度，也不会把多条线路变成单 IP 的链路聚合协议。
- 仅可在本人拥有或已获授权的设备与网络上使用，不得用于绕过未经授权的访问控制、安全措施或平台限制。
- 虚拟网卡模式在未接入 `TunStack` 实现前，TCP 流量不会被转发；这是已知限制而非 bug。

## 与桌面端的对应关系

| 桌面端（Go + Wails + Wintun/WFP） | 移动端（Kotlin + Compose + VpnService） |
| --- | --- |
| 系统代理模式（HTTP/SOCKS5） | `Socks5Server` / `HttpProxyServer` |
| 源地址绑定 + `IP_UNICAST_IF` | `NetworkBinder.bindSocket(Network)` |
| 虚拟网卡：Wintun + sing-box.exe | `HypoMuxVpnService` + 可插拔 `TunStack`（建议 sing-box） |
| Core 独立服务（最小权限） | `EngineService`（前台服务） |
| 分流规则（进程/域名/IP） | `RuleMatcher`（域名后缀/CIDR/应用包名） |
| hypomux-engine.exe | `AggregationEngine` |

## 开源协议

AGPL-3.0，与上游项目一致。

## 致谢

本项目受桌面端 [HypoMux](https://github.com/Hypostasis-Cat/HypoMux)（作者：[@Hypostasis-Cat](https://github.com/Hypostasis-Cat)，Paton）启发，沿用了其多网卡聚合与双模式（系统代理 / 虚拟网卡）的核心概念与设计思路。感谢原作者将多链路流量聚合这一理念以开源形式（AGPL-3.0）分享给社区，本移动端在此基础上以 Android 原生能力重新实现。
