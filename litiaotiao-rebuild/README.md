# 李跳跳

Android 无障碍工具：自动跳过应用启动广告和弹窗广告，另外提供一批后台保活相关的小工具。

- 包名 `hello.litiaotiao.app`；debug 构建带 `.rebuilt` 后缀，可以和官方版并存安装
- `minSdk 24` / `targetSdk 33` / `compileSdk 34`，Java
- 单机应用，不申请网络权限，不收集任何数据

## 功能

| 模块 | 说明 |
|---|---|
| 规则引擎 | 四种匹配方式：关键字（`keywords`）、文本列表（`texts_task2`）、布局指纹（`DOCC`）、弹窗规则（`popup_rules`），命中后按配置的点击方式关闭广告 |
| 应用列表 | 扫描已安装应用，逐个开启/关闭跳过，支持青少年弹窗、圆形倒计时、手势点击等开关 |
| 单应用配置 | 眼图确认延时、搜索轮数、点击方式、自定义规则、规则导入导出 |
| 锦囊 | 跳过提示文案、前台服务通知、隐藏最近任务等 |
| 更多 | 应用列表、锦囊、后台保活提示、规则的导入与导出 |
| 小程序广告 | 微信不暴露小程序窗口，改用「使用记录判断前台 + 截图识别 + 手势点击」跳过开屏广告，可在更多页关闭 |

## 环境与构建

```bash
# JDK 17+，Android SDK 34
./gradlew :app:assembleDebug          # 产出 app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # 23 个纯 JVM 单测
```

## 安装与使用

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

首次打开后手动开启无障碍服务：设置 → 无障碍 → 已下载的应用 → ♥李跳跳。

## 项目结构

```
app/src/main/java/
├── hello/litiaotiao/app/         界面与无障碍服务（11 个类）
│   └── task/                     无障碍任务：关键字 / 文本 / 布局指纹 / 弹窗规则 / 小程序广告（6 个类）
├── engine/                       数据层与规则引擎：RuleStore、内置规则、广告帧判定、点击目标、适配器（10 个类）
└── runtime/                      主线程与崩溃守护（3 个类）
app/src/test/java/                纯逻辑单测（34 个用例）
docs/                             类职责、验证记录、还原过程
```

## 测试

`app/src/test` 下的单测覆盖文本表达式匹配、规则合并与 `popup_rules` 解析，全部不依赖设备：

```bash
./gradlew :app:testDebugUnitTest
```

设备侧验证（安装、启动、无障碍绑定、规则点击端到端）记录在 [`docs/VERIFY.md`](docs/VERIFY.md)。

## 文档

- [`docs/CLASS-MAP.md`](docs/CLASS-MAP.md)：类职责对照表
- [`docs/VERIFY.md`](docs/VERIFY.md)：构建与设备验证记录
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)：工程来源与还原过程（含加固包结构、字节码问题与修法）
- [`docs/WECHAT-MINI-AD.md`](docs/WECHAT-MINI-AD.md)：微信小程序广告跳过的实现原理、调参与踩坑记录

## 已知限制

- 关键字、文本列表、布局指纹三条任务链在设备上尚未实测，目前只有弹窗规则做过端到端验证
- 前台服务通知、规则导入导出未在设备上实测
- release 未开启 R8，dex 未混淆，包体积约 8 MB（四种 ABI 的 `libmmkv.so` 占 2.5 MB）

## 法律

仅供个人学习与分析。原应用及其素材的权利归原作者所有，请勿重新分发本工程或其产物。
