# 几枝 Lite

`package:jizhi-lite` · `jizhi-lite/` · 独立 Android 应用，只有 Gradle `:app` 模块。迁入后保留原应用 ID、页面、小组件行为和内置资源；不接入其他应用的依赖、存储或发布流程。业务语言见[诗文阅读](../../requirements/contexts/poetry-reading.md)，构建与数据维护命令见[应用 README](../../../jizhi-lite/README.md)。

- **阅读入口**：[MainActivity](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/MainActivity.kt)持有篇目与作者两种列表，调用 Repository 的分组搜索；[DetailActivity](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/DetailActivity.kt)接收列表下标或小组件传入的 `workId`，展示正文和可选译文。
- **离线数据**：[Repository](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/data/Repository.kt)在进程内同步初始化三个压缩资源并建立篇目 ID 索引；原始数据库不参与应用构建或运行。数据对象见 [Models](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/data/Models.kt)。
- **小组件**：[QuoteStore](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/QuoteStore.kt)在本应用的 `widget` SharedPreferences 中保存当前日期和名句下标，所有实例共用；[PoemWidgetProvider](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/PoemWidgetProvider.kt)组织刷新、换句与详情跳转。[WidgetRenderer](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/WidgetRenderer.kt)将字体排版结果绘成位图交给 RemoteViews。
- **刷新调度**：[DailyRefresh](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/DailyRefresh.kt)安排下一天本地时间 00:05 的闹钟，精确调度不可用时使用原有非精确调度；[BootReceiver](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/BootReceiver.kt)处理开机和应用更新。系统声明见 [Manifest](../../../jizhi-lite/app/src/main/AndroidManifest.xml)。
- **维护边界**：[build_data.py](../../../jizhi-lite/tools/build_data.py)接收显式数据库、字体路径，生成 assets；同目录诊断脚本不属于构建或自动化测试。源项目的原库和完整字体不随包迁移，避免运行期或构建期依赖本机提取目录。
- **补充库**：[data/jizhi-supplement.db](../../../jizhi-lite/data/jizhi-supplement.db)是独立维护资产，保存主篇目注释与赏析、经典补充阅读、分类摘句和排版信息；不随 APK 打包，当前应用也不读取它。各表保留原始 `_id`，额外以 `source_rowid` 保存源行身份，避免 `guwen_new` 的重复 ID 被去重丢失。范围、关联与原样保留规则见[补充库说明](../../../jizhi-lite/data/README.md)，只读提取入口为 [export_supplement.py](../../../jizhi-lite/tools/export_supplement.py)；后续功能从此库按需导出或读取，不依赖本机临时原库。
- **签名边界**：[应用配置](../../../jizhi-lite/app/build.gradle.kts)仅从包目录的本机 `keystore.properties` 读取发布凭据，密钥与配置不入 Git；没有配置时可构建调试版和未签名发布版。迁移机器保留原密钥，避免改变既有安装的签名身份。
