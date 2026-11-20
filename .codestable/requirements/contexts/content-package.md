# 内容数据包

`context:content-package` · 本上下文拥有外部发布物的接纳、活动版本与内容库生命周期；图鉴消歧与个人记录归[离线图鉴](offline-encyclopedia.md)。

- **`.svdata` 数据包**是含 `manifest.json`、`stardew.db`、图片及报告的 ZIP 发布物。发布级契约为 `format=stardew-offline-data`、`manifestVersion=2`、`schemaVersion=5`、`contentContract=player-facts-v1`、`language=zh-CN`、`publishable=true`，且实际结构、事实、关系、条件、质量和视觉校验通过。真实发布包从外部取得，不随仓库分发。
- **活动 v5 包**（`active_v5`）是应用正在读取的包；**兼容上一 v5 包**（`previous_compatible_v5`）完整验证后才能用于新版回滚。**固定旧 v4 包**（`pinned_legacy_v4`）只供旧 App 整版恢复，不进入新版查询或普通回滚，也不在设备上转换。
- 导入先在 staging 安全解压并验证，拒绝路径越界、超限、未知必需能力、损坏结构及缺失的已声明图片。清单须与数据库、图片与报告绑定；新库打开并原子切换指针之后才视为启用，导入失败保留原活动状态。验证当前活动包失败时停用；上一包也只有重新验证且打开成功才可接替。
- 活动包查询与目录替换使用同一生命周期锁；仓储不持有跨切换的 SQLite 句柄。这也保护同 ID 替换不让旧查询继续读取被替换文件。活动内容库只读。
- 只有外部真实发布包可以证明发布路径，fixture 只证明行为边界。安装验收至少覆盖 API 26/30/36、320/360/411dp 手机及 ≥ 600dp 平板、字体缩放 1.0/1.3/2.0、浅色和深色，以及真实包查询、切换和回滚；发布候选至少在一台真机开启 TalkBack。内容包导入/全验证 p95 ≤ 30s；活动包冷启动到可交互 p95 ≤ 2s。操作入口见[发布指南](../../../valley-dex/docs/release.md)。

锚点：[DataPackageContract](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/datapackage/DataPackageContract.kt)、[DataPackageValidator](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/datapackage/DataPackageValidator.kt)、[DataPackageManager](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/datapackage/DataPackageManager.kt)。
