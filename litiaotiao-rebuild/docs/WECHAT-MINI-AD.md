# 微信小程序开屏广告跳过

面向维护者：说明这个模块为什么必须绕开无障碍、触发与识别的具体做法、参数怎么调，以及实测踩过的坑。

## 为什么单独实现

微信的小程序页面**不对无障碍暴露任何内容**，所以内置的四种规则（关键字、文本、布局指纹、弹窗规则）在微信里完全无效：

- `getRootInActiveWindow()` 只返回一个空节点；
- `getWindows()` 的窗口列表里**连微信的窗口都没有**（对比：切到设置时能正常看到 `pkg=com.android.settings` 的应用窗口）；
- 微信窗口的 `TYPE_WINDOW_STATE_CHANGED` 事件**不会送达**无障碍服务（桌面、设置等应用的事件都正常）。

内置规则里 `com.tencent.mm` 的 `keywords` 因此保持为空，微信走的是下面这条独立链路。

## 关键事实（全部实测）

| 事实 | 数据 |
|---|---|
| 前台页面可从系统使用记录读到 | `ACTIVITY_RESUMED` 事件带类名，小程序为 `com.tencent.mm.plugin.appbrand.ui.AppBrandUI00/01/02` |
| 「跳过」文字位置固定 | 1080×2400 屏上白字外接框约 x=100~447、y=168~203，点击点取 (290,185) |
| 广告帧可被像素统计识别 | 该区域白点约 1737~2072，非广告帧为 0，纯白加载页为 40700 |
| **前 1 秒点击无效** | 手动点击同样无效；+180ms 点击广告无反应，+1.1s 之后一击即中 |
| 截图接口有频率限制 | 间隔低于约 333ms 返回错误码 3（`INTERVAL_TIME_SHORT`） |
| 截图能力需显式声明 | `android:canTakeScreenshot="true"`（能力位 128），手势需 `canPerformGestures` |

## 实现结构

### 触发：使用记录轮询（`LttService`）

微信不发事件，只能主动查询前台页面：

- `UsageStatsManager.queryEvents(now-2.4s, now)`，取 `ACTIVITY_RESUMED` 且类名以 `plugin.appbrand.ui.AppBrandUI` 开头的记录；
- 用事件时间戳去重——同一窗口会连续命中多次，不去重会出现「同一次打开反复执行」；
- 轮询间隔自适应：微信在前台 400ms、其余 1200ms、命中小程序后 2.5 秒内 150ms；
- 仅在亮屏、总开关与「小程序广告」开关同时开启时查询，其余情况直接返回。

需要 `PACKAGE_USAGE_STATS` 权限（用户在系统「使用情况访问」里授予）。未授权时 `queryEvents` 返回空，功能静默失效——所以「更多」页里打开该开关时会跳转授权页。

### 识别与点击（`WeChatAdTask`）

```
小程序页面 resume
   → 按 340ms 绝对节奏连续截图
   → AdFrameDetector 判定「跳过」区域
   → 首次命中记为 t0
   → t0 + 1100ms 发出点击（用 t0 之后 250ms 内的最新帧作依据）
   → 350ms 后回看：广告已消失结束；仍在则补点，最多 3 次
```

节奏用「上次截图开始的时刻 + 340ms」计算，而不是「回调后再延时」——后者会把实际间隔拉长到约 500ms。

### 判定（`engine/AdFrameDetector`）

按「与底色的对比度」判定，不认具体颜色，因此深浅底、彩色字都能覆盖：

- **底色估计**：取区域四周边缘一圈像素的亮度中位数，中间的文字不影响估计；
- **文字像素**：亮度与底色相差 ≥ 90 的像素；
- **数量与形状**：文字像素 800~6000，外接框 60~520 × 12~64（单行文字形状）；
- **两帧一致性**：连续两帧的位置偏移 ≤ 8px、尺寸差 ≤ 16px、像素数差 ≤ 50%，才认定是同一块文字。

前两条解决「背景颜色变化」，后两条解决「照片噪点误判」：纯白加载页、纯色标题栏没有任何对比像素，照片底噪点的外接框会撑满整块区域，都过不了形状约束。

## 踩过的坑

| 坑 | 现象 | 结论 |
|---|---|---|
| 以为要靠无障碍事件触发 | 加 `TYPE_WINDOWS_CHANGED` 后微信仍然一条事件都没有 | 不是事件类型问题，微信把窗口整块隐藏了，只能换触发源；该订阅已恢复原状——多订阅窗口变化会让输入法、Toast 等临时窗口切换 `currentPackage`，把普通广告正在跑的任务取消掉 |
| 用「白点数量」判广告 | 白底广告被判成加载白屏；黄字、浅灰字直接漏判 | 改成对比度判定（与底色亮度差 ≥ 90），不再依赖具体颜色 |
| 在主线程保存证据截图 | 点击被 PNG 压缩顶后 300~900ms，参数怎么调都不变快 | 耗时操作不能放在点击路径上 |
| 失败后固定等 250ms 再重试 | 截图频率限制导致反复报错码 3，空耗预算 | 改成绝对节奏 340ms，失败也按节奏重试 |
| 广告刚渲染就点击 | 点击被吞，回看才发现广告还在 | 微信前 1 秒不响应，必须等到 t0+1100ms |
| 回看间隔 700ms | 一次没关成时要等 700ms 才补第二下 | 缩短到 350ms，最多补到 3 次 |
| 同一 resume 事件重复读取 | 识别流程在 2 秒内被反复触发 | 记录事件时间戳去重 |
| 调试日志里出现大量 `stillAd=true` | 误以为是坐标不对 | 先看点击的**实际**时刻，往往是链路延迟而非坐标问题 |

## 调参手册

坐标与阈值都以 1080×2400 为基准，代码内按屏幕尺寸等比换算。

| 参数 | 位置 | 含义 |
|---|---|---|
| `REGION_*`、`TAP_X/Y` | `WeChatAdTask` | 「跳过」区域与点击点 |
| `CLICK_DELAY_MS` = 1100 | `WeChatAdTask` | 广告出现后多久才点击（微信侧门槛） |
| `CAPTURE_SPACING_MS` = 340 | `WeChatAdTask` | 截图间隔，低于 333 会报错 |
| `VERIFY_DELAY_MS` = 350 | `WeChatAdTask` | 点击后回看间隔 |
| `MAX_TAPS` = 3 | `WeChatAdTask` | 最多点击次数 |
| `CONTRAST_THRESHOLD` = 90 | `AdFrameDetector` | 文字与底色的最小亮度差，调小更灵敏、更容易误判 |
| `MIN/MAX_TEXT_PIXELS`、`MIN/MAX_TEXT_WIDTH/HEIGHT` | `AdFrameDetector` | 文字像素与形状边界 |
| `CONSISTENT_SHIFT/SIZE` | `AdFrameDetector` | 两帧一致性的位置与尺寸容差 |
| `USAGE_POLL_FAST/SLOW/BURST_MS` | `LttService` | 使用记录轮询节奏 |

新版式适配顺序：先跑一次拿到日志里的 `box=[...]` 与 `bgLuma=`，再改 `REGION_*` 与 `TAP_X/Y`；若文字像素数明显不同再调阈值。

## 验证与排障

日志标签：

```
LTT_USG  : appbrand=com.tencent.mm.plugin.appbrand.ui.AppBrandUI00
LTT_WXAD : ad first seen, wait 1100ms
LTT_WXAD : tap(290,185) at +1102ms clicked=true count=1
LTT_WXAD : verify at +1481ms stillAd=false
```

读法：`tap ... at +Xms` 是相对广告首次被识别到的时刻；`stillAd=false` 表示这一击生效。**先确认 `at +Xms` 是否接近 1100，再怀疑坐标和阈值。**

设备侧核对：

```bash
adb shell dumpsys accessibility | grep "Bound services"        # 服务是否真的绑定
adb shell appops get <包名> GET_USAGE_STATS                    # 使用记录权限
adb shell dumpsys usagestats | grep AppBrandUI                 # 小程序页面类名
```

单测覆盖像素判定：`app/src/test/java/engine/AdFrameDetectorTest.java`（深底白字、白底深字、黄字、浅灰字、纯白、纯深、照片噪点、细线、两帧一致/不一致）。

## 设备侧坑（小米 / HyperOS）

排查这个功能时踩到的系统问题，与代码无关但会让人误判：

- **无障碍「已开启」却不绑定**：侧载应用受「受限设置」限制，表现为设置里显示已开启、`Bound services` 为空、应用自身提示未开启。处理：
  `adb shell appops set <包名> ACCESS_RESTRICTED_SETTINGS allow`，或在「应用信息 → ⋮ → 允许受限制的设置」里放开，然后重新写一次启用项；若系统已拒绝过，需要重启一次才会重新拉起。
- **用应用商店身份安装可绕过该限制**：`pm install -i com.android.vending <apk>`，装完开启无障碍立即绑定，不需要重启。
- 无障碍服务名与包名要和用户看到的对得上，改名只改 `accessibility_service_label`，不影响功能。

## 已知限制

- 坐标与阈值来自当前小程序的广告样本，版式变化需要重新取样本；
- 文字压在**复杂照片背景**上时，对比度掩码会被背景细节污染（外接框撑满区域），会漏判而不是误点；
- 文字与底色亮度差不足 90（例如白字压在很亮的照片上）时识别不到；
- 只处理「跳过」文字位于屏幕左上方那一条的版式，右上角胶囊按钮或异形版式需要单独适配；
- 依赖「使用情况访问」权限，用户关闭后功能静默失效；
- 微信会持续加强防护：开发期间就观察到它从「节点可读」变为「窗口完全隐藏」。若某天连使用记录也拿不到，这条链路需要重新设计；
- 1.1 秒的等待是微信自己的门槛，不属于可优化空间。
