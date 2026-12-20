# 卫戍信标 · 0.15 终端导航与悬浮窗

Android 12 及以上，目标 API 36。Java 原生控件，含 ONNX Runtime Android 1.22.0 及 PP-OCRv4 本地识别模型。竖屏终端、横屏验证区、悬浮窗、BLE 广播与扫描、前台状态检测和本地邀请解析共用一个 APK。本版包含游戏内发现修复、双向好友申请和本机交汇档案。远程消息及账号同步尚未实现。首次进入后按两步引导选择运行模式、授权或跳过。仅游戏期间保留一键打开明日方舟的入口。

## 页面与数据

- Terminal.java 负责首次引导和「附近、通讯、交汇、我的」导航。Art.java 提供原生按压反馈、转场与信号塔动效，跟随系统动画开关。首次进入时分配本机展示用六位编号，不是全局唯一的账号。代号和简介只保存在本机，不会通过蓝牙发出。
- 附近列表来自实际 BLE 扫描，同一轮发现期间按出现顺序分配临时编号。双方同意后可互发 14 条固定短语、1 至 99 分钟、四种难度或游戏邀请。通讯只在本次发现期间有效，附近编号不作为好友身份。只有双方主动同意记录交汇或成为好友，才会保存本机档案。
- 点击右上角铃铛，主动粘贴游戏邀请。解析成功会在首页及通讯页显示邀请卡，可复制原文或仅复制密钥。「清除本次邀请」清除页面内存，不会修改系统剪贴板。
- 在终端设置中可以切换发现与运行模式，配置权限、临时显示、查看悬浮窗诊断和打开横屏验证区。游戏悬浮窗新增通讯列表、申请、快捷交流、接收与发出同盟邀请。
- 资源中包含用户提供的四档难度图标及 Bender 字体，字体许可见 app/src/main/res/raw/bender_ofl.txt。游戏相关素材权益归原权利人所有。

## 本机好友与交汇

- 在已同意的通讯中可选择仅记录交汇或添加好友，双方都能发起、撤回和拒绝。申请在 90 秒后失效。临时通讯中拒绝关系申请不影响快捷短语和邀请。无需注册或服务器。
- Book 保存最多 32 份本机档案。每份单独保存双方配对凭据、本机序号与备注、好友状态和最近 50 次日期。存储在应用私有 SharedPreferences，未单独加密，禁用应用备份。请使用内部测试数据。双方任一方暂停记录，下一次建立通讯时双端均不新增日期，仍可识别原好友。删除仅作用于本机，对方设备可自行移除旧档案。
- Channel 通过 [Android SSLParameters](https://developer.android.com/reference/javax/net/ssl/SSLParameters#setApplicationProtocols(java.lang.String%5B%5D)) 在 TLS 建连时协商扩展。Bond 在双方批准临时通讯后处理申请和回执，Recognition 使用系统 [HmacSHA256](https://developer.android.com/reference/javax/crypto/Mac)、每次连接的新随机数及定长响应进行匹配。广播不携带静态好友凭据。好友仅表示双方保存过这段关系，不能验证游戏账号。双方都要升级至本版才能完整测试。
- 突然断电或最后一条确认丢失可能造成单端残留，需在本机移除后重新申请。删除、换机、清除数据后不支持云恢复。没有好友远程推送或设备间黑名单。

## v0.15 交互

- Terminal.nav 使用四个独立图标、薄荷绿选中标识与通讯未读数。桌面图标使用自适应图层，另提供单色版本。信标标签复用同一套信号塔图形。
- Panel.Handle 按系统触摸阈值区分轻点与拖动，拖动时取消子控件的点击。只从标题栏和收起标签开始移动，内容区保留滚动行为。重开时恢复展开位置。拖动标签或改变屏幕方向后重新计算位置。
- Dock 在主页将左上角与标题绑定为收起，子页保留左箭头返回。右侧减号始终可收起，扫描图标独立响应轻点。

## 悬浮窗与角色资料

- 参考旧网页原型，收起时为可拖动贴边的信标标签，展开显示信号塔人数、收到邀请、发出邀请和快捷交流。点击人数或快捷交流可以申请通讯。发出邀请中保留本地解析入口。右上角扫描图标单独进入识别确认。
- 识别路径一为「我的 → 游戏角色 → 从截图识别」，仅访问系统文件选择器返回的图片。路径二为悬浮窗「识别一次」，由 Capture 请求本次系统授权，FrameService 通过 ImageReader 获取一帧，立即释放虚拟显示并结束投影。参见 [Android 屏幕投影指南](https://developer.android.com/media/grow/media-projection)。系统提示可能使用录屏字样。拒绝时不取帧。
- Reader 在本机检测横屏主页左侧的文字，定位 ID 后读取其上方的昵称与等级。区服、偏好难度手动选择。未保存原始画面或写入日志。未确认的结果暂存于进程内存。用户确认后本机单独保存资料，可解除关联。不能验证游戏角色归属，不是登录凭据，不会自动同步。
- 交付源码含 ocr/classes.jar、ocr/lib 和 app/src/main/assets，构建时一起打包。依赖说明和许可证位于 app/src/main/assets/licenses。源码包不含签名密钥或测试用游戏截图。
- 部分系统可能隐藏悬浮窗或返回黑屏。授权期间若系统判定游戏已切到后台，仅游戏期间模式可能暂停发现。横屏分辨率、游戏 UI 缩放和昵称字体差异需真机检验。请核对每一项结果再确认。

## 构建

Windows PowerShell，在解压后的源码根目录执行。需要 JDK 21、Android SDK Platform 36 和 Build Tools 36.0.0。可通过 ANDROID_HOME 和 JAVA_HOME 设置位置，也可传入路径。

```powershell
.\build.ps1 -Sdk 'C:\Program Files (x86)\Android\android-sdk' -Jdk 'C:\Program Files\Android\openjdk\jdk-21.0.8'
```

直接用 Android SDK 的 aapt2、d8、zipalign 和 apksigner。结果为 build/Beacon.apk。首次构建在 build 目录创建本地测试签名，签名文件不随源码分发。自行编译与交付包的签名可能不同，请在独立测试设备上安装，勿用测试签名发布。

## 测试

JDK 的 java 和 javac 需要在 PATH 中。在源码目录执行以下命令验证协议和解析器。

```powershell
$pkg='app/src/main/java/fan/beacon'
javac -encoding UTF-8 -d build/checks "$pkg/Peers.java" "$pkg/Invite.java" "$pkg/Presence.java" "$pkg/Phrases.java" "$pkg/Recognition.java" tests/Checks.java
java -ea -cp build/checks fan.beacon.Checks
```

## 代码入口

- Home 管理授权、模式和启停。本机保存选中的模式、服务状态及最近 10 条状态变化，诊断界面可以清除记录。切换到手动时停止，切换到其他模式时，若之前已运行且权限足够，则直接沿用会话。若之前已停止，需明确点按钮启动。
- Signal 在用户操作后启动 connectedDevice 前台服务，提供通知停止按钮。当前是短期试验版本，手动模式不自动恢复，其他模式用 START_STICKY 请求系统恢复，不做开机启动。系统不保证服务一直存活。发布前需要重新评估长时间待命的功耗、服务类型适配和平台上架要求。
- Game 按使用事件推断前台状态。对官服和 B 服的活动分别跟踪，使用重叠时间窗补读延迟事件。无确认事件时，横屏下使用最近使用时间比较作为悬浮窗备用判断，不保存其他应用的历史，也不据此广播游戏状态。锁屏时按非前台处理。每约 1 秒检查一次，多窗口、分屏、锁屏恢复、游戏分身和部分厂商系统仍有误判可能。
- Radio、Peers 处理同协议广播。新版广播在 128 位服务标识后附加状态字节、服务端口号和八字节临时证书指纹。旧版广播只参与显示人数。临时标识约 10 分钟轮换或在重新开始广播时更新。接收端在内存中短暂使用蓝牙设备对象去重，18 秒未收到信号即移除。标识与设备地址一起变化时仍可能短暂重复。广播未经身份验证，数量仅供测试。
- 开始发现、进入游戏、手动重扫和未收到申请方广播时会触发短时快速搜寻。游戏中在应用内按服务标识筛选，平时恢复系统过滤。只处理本应用协议，忽略超过 18 秒的延迟结果。兼容 [单次与批量回调](https://developer.android.com/reference/android/bluetooth/le/ScanCallback)。切换时限制启动频率，扫描失败单独重试。亮屏游戏时的功耗和后台限制仍需真机检查，参见 [Android BLE 扫描说明](https://developer.android.com/reference/android/bluetooth/le/BluetoothLeScanner)。
- Panel 由用户点击后短暂获取焦点读取当前剪贴板，仅在内存中解析。Range 是横屏测试页。Invite 处理完整邀请和单独密钥。仅点击复制按钮才写入剪贴板。没有后台剪贴板监听。
- APK 不声明互联网、定位或无障碍权限。单次识别声明 mediaProjection 类型前台服务，逐次由用户授权。附近广播可以被无线范围内的其他接收端观察，开启使用情况访问并运行发现后会发送是否在游戏前台的状态位。测试结束请停止发现。

## 临时通讯

- Courier 在蓝牙发现运行期间监听 BLE L2CAP 通道，Channel 用 Android 系统 TLS 1.3 包装字节流，发起端始终核对接收端的临时广播指纹。接收端用实时收到的申请方广播或双方当面比对的完整临时指纹核对客户端证书。信标、广播与本机代号均无法证明现实身份或游戏账号归属。禁止把短指纹视为长期身份凭据。试验版未做独立安全审计，请勿发送账号口令等私密内容。
- 收到连接时若没有匹配广播，先补扫约 3.5 秒。未匹配时最多同时显示 3 条待核对提示，约 55 秒内可当面对照申请页显示的 4 组字符，也可以直接拒绝。后续收到匹配广播时自动继续。核对阶段不计入附近人数，不接收应用消息。TLS 成功并收到合法申请后仍需明确同意通讯。每个请求有效 90 秒，最多同时处理 12 个连接。拒绝后有针对本次临时标识的 60 秒冷却。通讯前无需服务器或 Wi-Fi。
- Talk 负责竖屏，Dock 负责游戏悬浮窗。聊天消息仅传枚举编号。双方同意后才接受短语和游戏邀请。每个会话等待上一条回执后才能发送下一条。收到表示对方应用已接收，未确认不代表对方一定没有收到。
- 近期会话只放在进程内存，单个会话最多保留 50 条，停止发现后清除。用户自己导入的邀请草稿由竖屏页面单独持有，可清除。临时证书密钥在 Android Keystore 中生成，停止发现后申请删除，异常退出遗留的项目临时别名在下次创建本机身份时清理。
- 蓝牙通道参考 [BluetoothAdapter](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#listenUsingInsecureL2capChannel()) 和 [BluetoothDevice](https://developer.android.com/reference/android/bluetooth/BluetoothDevice#createInsecureL2capChannel(int))，TLS 处理使用 [SSLEngine](https://developer.android.com/reference/javax/net/ssl/SSLEngine)。

## 测试目标替换

验证前台切换时，另建临时源码副本并将 Game.java 和 AndroidManifest.xml 查询项中的官服包名替换为 com.android.deskclock，编译并在测试模拟器运行。恢复交付版本时使用原项目构建。代测只验证系统事件和界面切换。不要把测试副本当成交付 APK。

