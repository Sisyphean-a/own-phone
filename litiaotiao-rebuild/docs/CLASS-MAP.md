# 类职责对照表

本工程已全部语义化：类名、字段名、方法名、资源 id、字符串键名都按职责命名，源码中不再有
`f2` / `g2` 包、单字母类或 `f2713z` 形式的字段。下表是**当前**结构，末尾附「原始混淆名 → 现名」对照。

## engine —— 数据层与规则引擎（9 个类）

| 类 | 职责 |
|---|---|
| `RuleStore` | **数据层**。规则 JSON 读写与合并、MMKV 存取、节点 view id / 坐标 / 包名取值、Toast、屏幕尺寸、桌面包排除 |
| `BuiltInRules` | 内置规则库：包名 → 规则 JSON 片段 |
| `ClickTarget` | 弹窗点击目标：候选文本列表 + action + 触发次数 |
| `KeywordSpec` | 关键字匹配参数：原文、小写形式、文本/描述长度上限 |
| `AppEntry` | 应用信息条目（已安装应用），按标签排序 |
| `SwitchEntry` | 开关项数据：标题、副标题、状态、两个回调 |
| `SwitchListAdapter` | 开关列表的 `RecyclerView.Adapter` |
| `OemAutoStartPages` | 各厂商自启动/后台管理页面入口表 |
| `OemHints` | 各厂商 ROM 的保活设置提示文案 |

## hello.litiaotiao.app —— 应用骨架（11 个类）

| 类 | 职责 |
|---|---|
| `LttApp` | Application：MMKV 初始化、主线程循环守护、全局异常接管 |
| `LauncherActivity` | 启动页：SplashScreen + 首启预热，随后跳 `MainActivity` |
| `MainActivity` | 主页：总开关、无障碍服务健康检查、公告弹窗、版本迁移 |
| `LttService` | **核心**。无障碍服务：事件分发、按应用派发任务、节点点击/手势、前台通知、息屏清理 |
| `NodeMatcher` | 节点匹配器：关键字包含 / 关键字或坐标 / 文本表达式（`=` `+` `-` 子串、坐标） |
| `AppListAdapter` | 应用列表适配器（图标异步加载 + 未成年人弹窗过滤） |
| `AppsActivity` | 应用列表页 |
| `AppSettingActivity` | 单应用规则配置页 |
| `TreasureBagActivity` | 「锦囊」页：批量开关、通知权限、隐藏后台等 |
| `MoreActivity` | 「更多」页：应用列表、锦囊、保活提示、规则导入导出 |
| `MyBroadcastReceiver` | 开机自启 |

## hello.litiaotiao.app.task —— 无障碍任务（5 个类）

原 `LttService` 的 5 个内部任务类与全部节点遍历逻辑拆到这里，每个任务只负责一种匹配方式。

| 类 | 原内部类 | 职责 |
|---|---|---|
| `NodeTask` | `g` | 抽象基类：线程循环、超时、点击方式（`performAction` / 手势 / 返回键）、去重、延时 |
| `KeywordMatchTask` | `f` | 关键字匹配跳过按钮（`keywords` / `keywords_append` / 白名单 / 反序遍历） |
| `TextMatchTask` | `e` | 按 `texts_task2` 文本列表匹配，取面积最小的非排除节点 |
| `WindowLayoutTask` | `b` | 按布局指纹路径（`drawingOrder` + `childCount`）匹配整屏广告 |
| `PopupRuleTask` | `d` | 按 `popup_rules` 的 id 表达式逐条命中后点击 action（支持返回键与坐标） |

## runtime —— 运行时守护（3 个类）

| 类 | 职责 |
|---|---|
| `LooperGuard` | `while(true) Looper.loop()`，主线程异常后保持循环存活 |
| `CrashHandler` | `UncaughtExceptionHandler` 占位实现（与原版一致，不做处理） |
| `RuntimeState` | 全局单例状态 |

## 关键流程

### 一条弹窗规则怎么被执行

```
AccessibilityEvent
   └─ LttService.onAccessibilityEvent
        ├─ RuleStore.getRule(包名)              读该应用的合并规则 JSON
        ├─ RuleStore.isSkipEnabled(rule)        过滤被关闭的应用
        ├─ 包名变化 → 取消旧任务，按 task_type 位标记创建
        │     ├─ KeywordMatchTask / TextMatchTask
        │     └─ WindowLayoutTask（每个布局指纹一个）
        └─ 没有弹窗任务且有 popup_rules → PopupRuleTask
              └─ 任务线程池执行 run()
                   ├─ getRootInActiveWindow() 取当前界面
                   ├─ findTargetNode() 深度遍历匹配（NodeMatcher）
                   ├─ postProcess() 过滤（PopupRuleTask 过滤可编辑框）
                   └─ 命中 → performClick / tapAt(x,y) / GLOBAL_ACTION_BACK
```

### 规则 DSL

规则存在 MMKV，格式是 JSON：

```json
{"popup_rules":[{"id":"+查看原图 (","action":"+查看原图 ("}], "keywords":["跳过"]}
```

- `id`：节点定位表达式。`+` 前缀、`-` 后缀、`=` 精确、其余为子串；`&` 分隔多个候选
- `action`：点击目标文本，或 `GLOBAL_ACTION_BACK`，或 `x:..y:..` 坐标
- 其余键（`delay`、`click_way`、`clicks`、`keywords`、`node_whitelist`…）由字符串资源提供键名，
  取值见 `res/values/strings.xml`

## 原始混淆名 → 现名

| 原始 | 现在 |
|---|---|
| `hello.litiaotiao.app.a` | `AppListAdapter` |
| `hello.litiaotiao.app.b` | `NodeMatcher` |
| `f2.d1` | `engine.RuleStore` |
| `f2.a` | `engine.AppEntry` |
| `f2.a1` | `engine.SwitchEntry` |
| `f2.b1` | `engine.KeywordSpec` |
| `f2.z0` | `engine.ClickTarget` |
| `f2.s1` | `engine.SwitchListAdapter` |
| `f2.v0` + `f2.d1` 中的内置规则 | `engine.BuiltInRules` |
| `f2.g0` / `f2.f0` / `f2.t` / `f2.e0` | 合并进 `NodeMatcher` / 各 `NodeTask` 子类 |
| `f2.*` 单方法回调类 | 全部还原为 lambda 或局部方法 |
| `g2.a` / `g2.b` / `g2.c` | `runtime.LooperGuard` / `CrashHandler` / `RuntimeState` |
| `LttService.g` | `task.NodeTask` |
| `LttService.f` | `task.KeywordMatchTask` |
| `LttService.e` | `task.TextMatchTask` |
| `LttService.b` | `task.WindowLayoutTask` |
| `LttService.d` | `task.PopupRuleTask` |
| `LttService.a/b/c/d/e/f/g/h` 静态工具 | `LttService.performClick` / `isWideNode` / `findClickableAncestor` / `tapAt` / `findClickableTarget` / `isScrollableOrCollection` / `showForegroundNotification` / `showSkipToast` |
