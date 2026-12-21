# 卫戍信标 · 附近发现方案评估

v0.21 使用低功耗蓝牙（BLE）发现和蓝牙直连，可选 Wi-Fi Aware 辅助搜寻及独立数据通道。其余方案仅供评估。目标场景为同一教室、同一节车厢内大约 5～30 米的玩家。

## 当前三档

| 设置 | 请求的广播功率 | 本机首次纳入列表的信号条件 |
| --- | --- | --- |
| 近距 | 低 | 至少 −67 dBm |
| 标准（默认） | 中 | 至少 −85 dBm，设备未报告强度时也保留 |
| 广域 | 高 | 全部有效信标 |

已列出的信标允许 6 dB 波动，连续约 18 秒没有合格广播便从附近移除。这些数值是待真机校准的试验参数。广播功率影响别人能否发现你，接收筛选影响你看到谁。调小范围不能保证隐身。广域也无法单方面提高对方的发射功率。已建立的通讯独立于附近列表。

参考 [Android 广播功率](https://developer.android.com/reference/android/bluetooth/le/AdvertiseSettings)、[蓝牙权限](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions) 和 [Bluetooth SIG 对距离的说明](https://www.bluetooth.com/learn-about-bluetooth/key-attributes/range/)。

## 功耗与发现速度

扫描策略和范围档位分开选择，增强不会提高发射功率，也不会放宽接收门槛。节能可能推迟首次发现，增强在空场下仍保持常规扫描。测试时固定两台手机的位置、屏幕亮度、发现范围和游戏场景，比较关闭发现、节能、均衡和增强四组的每小时耗电、温升、首次发现时间与消息回执。锁屏全天发现场景另测。模拟器只用于核对策略和收发功能。

## 可选补充方案

### 1. Wi-Fi Aware 发现与通讯（实验）

双方都支持、允许并开启后，发布与订阅同一个服务。检测到约定的版本标记时，可短暂加快蓝牙扫描。无需同一热点或自建服务器。此项会增加无线电活动，默认关闭。仅启用辅助模式时，仍按蓝牙范围筛选人数。

双方单独开启 Wi-Fi 直连后，允许仅使用 Aware 信号发现和通讯，不受蓝牙档位影响。应用仍需要本机蓝牙服务运行。新增 INTERNET、ACCESS_NETWORK_STATE、CHANGE_NETWORK_STATE 以建立本地数据通道。Android 13 及以上声明附近 Wi-Fi 设备权限及 Wi-Fi 状态读写权限。Android 12 仅使用蓝牙，无需定位。参见 [Wi-Fi Aware 说明](https://developer.android.com/develop/connectivity/wifi/wifi-aware) 与 [WifiAwareManager](https://developer.android.com/reference/android/net/wifi/aware/WifiAwareManager)。

### 2. 同一局域网，适合宿舍或活动场地

使用 [Android NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd) 在局域网发布和发现服务，设备直接交换消息，无需公网服务器。需要 INTERNET。Android 17 上，应用目标 API 升到 37 后，持续自动发现还要申请 [ACCESS_LOCAL_NETWORK](https://developer.android.com/privacy-and-security/local-network-permission)。用系统选取器可缩小权限范围，但要用户手动选设备。

同一网络可能跨房间或楼层，访客网络的客户端隔离和组播限制也可能导致相邻设备无法互通。若引入，建议单列为“同网博士”，不要混入纯蓝牙人数。

### 3. Wi-Fi Direct，适合手动配对

无需路由器或服务器。除 Wi-Fi 和网络状态、INTERNET 等声明外，Android 13 起需要附近 Wi-Fi 设备权限，Android 12 需精确位置。部分发现接口要求系统开启定位。建组、兼容性和系统确认流程需要额外验证，建议优先用于主动连接。参见 [Wi-Fi Direct](https://developer.android.com/develop/connectivity/wifi/wifip2p)。

### 4. 定位与网络匹配，适合校园级组队

需要联网、位置权限和匹配后端，可租用云服务或使用托管后端。真正的后台持续定位还涉及后台位置权限。即使授予精确位置，[Android 给出的典型精度](https://developer.android.com/develop/sensors-and-location/location/permissions)也不足以稳定区分车厢、楼层或相邻教室。

成本包括在线状态过期、消息转发、流量和滥用处理。若要试点，优先使用自愿加入的短时活动房间，玩家输入同一活动码即可加入，无需上传坐标。这样只能判断同一活动，无法自动证明双方在附近。

## 建议的真机验证

- 两台手机分别在 5、10、20、30 米处测试三档，记录首次互见耗时、每方向十次消息的回执数、完整邀请能否收到。保留一组同位置不同档位的结果，排查单向发现。
- 分别测试空教室、有人遮挡、隔墙、游戏前台和小米游戏空间。退出范围后观察人数更新时间和再次出现时的提醒次数。
- Wi-Fi Aware 测试先检查两端支持和可用性，再验证切换 Wi-Fi、开热点、锁屏及蓝牙断开时的回退。确认重复发现同一位玩家只计一次。
