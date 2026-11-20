# 验证记录

全部结论来自实际执行，不是推断。

## 1. 构建链

```
$ gradle :app:processDebugResources     → BUILD SUCCESSFUL
$ gradle :app:compileDebugJavaWithJavac → 0 error
$ gradle :app:assembleDebug             → BUILD SUCCESSFUL
$ gradle :app:testDebugUnitTest         → BUILD SUCCESSFUL，23 个用例全通过
```

单元测试（`app/src/test`，纯 JVM，不需要设备）覆盖三块纯逻辑：

| 测试类 | 用例 | 覆盖内容 |
|---|---|---|
| `NodeMatcherPatternTest` | 8 | 文本表达式 `=` / `+` / `-` / 子串、带前缀未命中时退回子串、坐标表达式 |
| `RuleStoreMergeJsonTest` | 6 | 应用级规则 + 用户级规则合并：数组并集、标量后者优先、非法补丁抛异常 |
| `ClickTargetParseTest` | 7 | `popup_rules` 解析：`&` 多候选、`times` 缺省 1、缺 action 整条丢弃、青少年规则注入 |
| `OemHintsTest` | 2 | 8 个厂商键齐全、未知厂商返回 null |

为了让这些逻辑脱离设备可测，做了两处最小调整：`NodeMatcher` 把文本/坐标比较抽成静态纯函数，
`RuleStore.getClickTargets` 增加接收键名的重载（原方法委托过去）。行为不变，改动后重跑了
模拟器的规则点击验证（系统设置页自动进入电池页）。

产物：`app/build/outputs/apk/debug/app-debug.apk`，约 8.0 MB。
内含 5 个 dex（6,250 个类 / 47,403 个方法，其中 45,432 个有真实指令）、4 种 ABI 的 `libmmkv.so`。

## 2. 运行时（Android 15 / x86_64 模拟器）

用 `sdkmanager` 的 `system-images;android-35;google_apis;x86_64` 建 AVD 后实测。

| 检查项 | 命令 / 现象 | 结果 |
|---|---|---|
| 安装 | `adb install -r app-debug.apk` | `Success` |
| 冷启动 | `am start -W .../LauncherActivity` | `Status: ok`，`LaunchState: COLD`，跳转到 `MainActivity`，3.07 s |
| 原生库加载 | logcat `nativeloader` | `Load .../libmmkv.so ... ok` |
| MMKV 初始化 | logcat `MMKV` | `initializeMMKV root dir: /data/user/0/<pkg>/files/mmkv` |
| 崩溃 | `logcat \| grep "FATAL EXCEPTION"` | 0 |
| 主题 / 资源 | 截图 | 绿色 `Theme.App`、ActionBar 标题「派大星2.2」、头像 drawable 正常渲染 |
| 公告弹窗 | `uiautomator dump` | 标题「♥重要公告」+ 正文 + 「知道了」按钮，文案与代码一致 |
| 无障碍服务 | `dumpsys accessibility` | `Bound services: {Service[label=♥李跳跳2.2, capabilities=33, eventTypes=[TYPE_WINDOW_STATE_CHANGED, TYPE_WINDOW_CONTENT_CHANGED], notificationTimeout=1]}`（即 `onServiceConnected` 里 `setServiceInfo` 生效） |
| 总开关 | `input tap` + `uiautomator dump` | `switch_main` 切换后状态持久化到 MMKV |
| MMKV 落盘 | `run-as ... ls files/mmkv` | 生成 `litiaotiao.mmkv.me`(32 KB) / `.user` |
| 持久化 | 强杀后重启 | 弹出「被系统杀后台了‼️」，说明 `was_on_service_connected` 被正确读回 |
| 配置键链路 | `run-as ... cat files/mmkv/... \| strings` | 出现 `was_on_service_connected`、`keywords`、`popup_rules` |

最后一项是关键的端到端证据：`getString(R.string.was_on_service_connected)` 取到的字符串被直接当作
MMKV 的键使用，说明「R.string 还原 + MMKV 方法映射 + 资源配置」三者串起来是对的。

## 3. 对话框按钮映射的实证

这是反编译里最容易静默出错的地方（按钮文字和槽位对调），所以单独验证：

1. 从原包 `AlertController.AlertParams` 反查出三个按钮文字字段：`f121h` = positive、`f123j` = negative、`f125l` = neutral
2. 从原包 `AlertDialog.Builder` 实现反查：`d(String,l)` 写 `f121h`、`b(String,l)` 写 `f123j`、`c(String,l)` 写 `f125l`
3. 因此映射为 `b→setNegativeButton`、`c→setNeutralButton`、`d→setPositiveButton`
4. 交叉验证：原包英文按钮 `Cancel` / `Ok` 分别落在 `b` / `d`，映射后为 negative / positive，符合直觉
5. 运行时验证：`MainActivity` 的「不再提醒」走 `setNeutralButton`、「知道了」走 `setPositiveButton`，
   模拟器上两个按钮的位置与原文一致

## 4. 语义化改造后的回归

改名（类/字段/方法/资源 id/字符串键名）完成后逐项复验，`uiautomator dump` 读到的即最终 id：

| 页面 | dump 到的资源 id |
|---|---|
| `MainActivity` | `logo_main`、`switch_main`、`layout_feedback_main`、`text_feedback_main`、`underline_main`、`button_more` |
| `MoreActivity` | `item_settings`、`item_tools`、`item_weibo`、`item_support`、`item_share`、`item_tips` |
| `AppsActivity` | `button_search`、`list_apps`、`name_app_item` |
| `AppSettingActivity` | `icon_app_setting`、`switch_skip_app`、`switch_teen_popup`、`switch_round_countdown`、`switch_gesture_click`、`button_add_rule` |
| 新增规则弹窗 | `input_rule_id`、`input_rule_action`、`toggle_back_action` |
| `TreasureBagActivity` | `list_treasure_bag`、`text_treasure_bag_title`、`text_treasure_bag_content`、`switch_treasure_bag_item` |
| 深色模式 | `cmd uimode night yes` 后截图：`Theme.App` 夜间变体生效，窗口背景 `#121212`、弹窗深色 |

命令：`gradle :app:assembleDebug` → BUILD SUCCESSFUL；`adb install -r` → Success；全程
`logcat -b crash` 为空。

## 5. 规则引擎端到端实证

不只验证「服务绑定成功」，而是让引擎真的按规则点了一次：

1. 在模拟器里通过界面给 `com.android.settings` 新增弹窗规则：`id=Battery`、`action=Battery`
2. 确认落盘：`run-as ... cat files/mmkv/litiaotiao.mmkv.user | strings`
   → `1156888975{"popup_rules":[{"id":"Battery","action":"Battery"}]}`
   （`1156888975` = `"com.android.settings".hashCode()`）
3. `am start -a android.settings.SETTINGS`，2 秒内 `topResumedActivity` 从
   `SettingsHomepageActivity` 变成 `Settings$SubSettings` —— 说明事件 → 规则解析 → 节点匹配 →
   `performClick` 全链路生效

这一步同时抓到一个真实缺陷并已修复：`PopupRuleTask.tryClickTarget()` 原本把
`postProcess(getRootInActiveWindow())` 的返回值当作目标节点，跳过了 `findTargetNode()` 的规则匹配，
导致任务建了但永远不点。修复后匹配日志出现 `popup match Battery percentage`，同上导航发生。

## 6. 未覆盖项

| 项 | 原因 |
|---|---|
| 真实广告弹窗的自动跳过 | 需要装有广告弹窗的真机环境；引擎链路已在第 5 节用系统设置页跑通 |
| 前台服务通知（`LttService.showForegroundNotification()`） | 受用户配置 `foreground_service` 开关控制，默认关闭；未在模拟器上打开该开关 |
| 真机（Android 16 / arm64） | 验证期间设备未连接；模拟器已覆盖 x86_64 路径，arm64 由同一份 dex 驱动，仅 `libmmkv.so` 不同 |
