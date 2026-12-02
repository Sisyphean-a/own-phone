# 几枝 Lite

离线诗文阅读应用，提供篇目和作者检索、正文与译文阅读，以及每日一句桌面小组件。应用 ID 为 `app.jizhi.lite`，最低支持 Android 8.0（API 26）；不声明网络权限。

## 使用

- **篇目**：空搜索展示全部篇目；输入关键词后按“篇名”“作者朝代”分组，点击篇目进入详情。
- **作者**：展示作者姓名和简介；搜索按“作者”“简介提及”分组。作者列表没有独立详情入口。
- **详情**：展示篇名、朝代、作者、正文；有译文时展示译文，没有译文时隐藏该区域。
- **换一句**：主界面的“换一句”更新当前名句，并刷新已添加的小组件。
- **桌面小组件**：从系统桌面添加“桌面上的一句古诗”小组件。点击诗句换一句，点击出处打开关联篇目；未关联到篇目时显示“未找到对应篇目”。同一应用的所有小组件共用当前名句。

仅在存在桌面小组件时安排下一天本地时间 00:05 的刷新；移除最后一个小组件会取消计划。Android 12 及以上允许精确闹钟时使用精确调度，否则使用非精确调度；实际刷新时间受系统节电策略影响。添加小组件、应用启动、开机和应用更新会核对并重新安排刷新，不再额外每半小时轮询。应用没有单独的精确闹钟授权界面。

## 构建

用 Android Studio 打开本目录；它是独立 Gradle 工程，不要打开仓库根目录作为 Gradle 工程。

需要 JDK 17 或更高版本（Android Studio 自带 JBR 可用）、Android SDK Platform 36。Gradle Wrapper 使用 8.14，Android Gradle Plugin 为 8.11.1，Kotlin 为 2.2.20。首次构建需要下载 Gradle 和 Maven 依赖。

SDK 路径由 Android Studio 生成本机 `local.properties`，也可通过 `ANDROID_HOME` 配置。PowerShell 中执行：

```powershell
cd jizhi-lite
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

Git Bash、Linux 或 macOS 在本目录使用 `./gradlew` 运行相同任务。调试 APK 输出为 `app/build/outputs/apk/debug/app-debug.apk`。

### 发布签名

`app/build.gradle.kts` 从本目录的 `keystore.properties` 读取发布签名。该文件和 `app/*.jks`、`app/*.keystore` 均被 Git 忽略；不需要发布签名即可构建调试版。迁移机器保留了原签名文件与本机配置，其他机器需自行准备。

创建 `keystore.properties`，路径相对本目录，示例中的占位值须替换：

```properties
storeFile=app/jizhi-release.jks
storePassword=<密钥库密码>
keyAlias=<密钥别名>
keyPassword=<私钥密码>
```

```powershell
.\gradlew.bat :app:assembleRelease
```

有签名配置时输出 `app/build/outputs/apk/release/app-release.apk`；没有配置时输出 `app-release-unsigned.apk`，安装前需另行签名。保留原应用签名才能直接覆盖同包名的既有安装。

## 内置数据与字体

构建直接使用 `app/src/main/assets/` 中现成的只读 SQLite 数据库和子集字体，不依赖原始数据库、Python 或迁移前的目录：

| 文件 | 内容 |
| --- | --- |
| `library.db` | `works` 篇目、`writers` 作者、`quotes` 名句及关联篇目 `workId` |
| `fonts/ming.otf` | 应用文本和小组件渲染使用的子集字体 |

首次读取时，应用在后台将内置库复制到缓存目录并只读打开；升级后使用新安装版本的缓存副本，缓存被系统清理后可重新生成。首页仅缓存列表索引，正文与译文打开详情时查询，小组件按下标读取名句。各表的 `position` 保留原列表顺序，因此已有名句偏好下标继续有效。

数据与字体来自迁移前项目的内置资源。原始 `jizhiV4.db` 和字体 `zhao.otf` 未纳入仓库；仅在重新生成或诊断数据时需要自行提供。生成器按源库已有字段导出，不额外执行整库繁简转换。

原库中的注释、赏析、经典补充阅读、分类摘句和排版数据另存为 [独立补充库](data/README.md)。该 SQLite 文件随项目保留，可按原始 ID 查询；当前应用构建和运行不读取它，后续可按需接入。

### 重新生成数据

在本目录使用 Python 3，并安装字体工具：

```powershell
python -m pip install fonttools
python tools/build_data.py --database <原始数据库路径> --font <原始字体路径>
```

命令读取原库的 `guwen`、`writer`、`sentence` 表，通过 `tools/library_data.py` 重写 `library.db`，并生成 `fonts/ming.otf`；名句关联在生成期计算，运行时通过 `workId` 查找篇目。字体按字符出现频次覆盖率 99% 选字，并受原字体可用字形限制，不能据此认为所有罕见字都有字形。

可先用 `--output ../.tmp/jizhi-lite/generated` 检查生成结果；确认后再写回正式 assets。重新生成可能改变名句与篇目的关联，应检查结果后再发布。

### 回归检查

在本目录执行 `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`，检查搜索分组、异步结果时序和 Android 构建；执行 `python -m unittest discover -s tools -p test_library_data.py -v`，检查内置库字段、顺序及生成失败时的原资产保护。

### 数据诊断工具

所有脚本都用 `--database <路径>` 显式指定原库，并以只读方式打开；`--help` 可查看参数。这些是维护用分析脚本，不是应用自动化测试。

| 脚本（位于 `tools/`） | 用途与额外参数 |
| --- | --- |
| `check_boxes.py` | 统计源库中的方框与特殊字符 |
| `diagnose.py` | 检查繁简映射及缺字恢复候选 |
| `font_freq.py` | 统计字符频次与字体覆盖档位 |
| `font_tiers.py` | 比较字体子集；另需 `--font <路径>` 和 `fonttools`，默认输出到仓库根 `.tmp/jizhi-lite/font-tiers/` |
| `match_test.py` | 统计作者、篇名匹配情况 |
| `match_test2.py` | 比较篇名精确、归一化和正文片段匹配；全库扫描可能较慢 |
| `test_opencc.py` | 抽样比较繁简转换；先安装 `opencc-python-reimplemented` |

## 维护入口

- [应用配置](app/build.gradle.kts)与 [Manifest](app/src/main/AndroidManifest.xml)
- [主界面](app/src/main/java/app/jizhi/lite/MainActivity.kt)与[详情](app/src/main/java/app/jizhi/lite/DetailActivity.kt)
- [离线仓库](app/src/main/java/app/jizhi/lite/data/Repository.kt)与[桌面小组件](app/src/main/java/app/jizhi/lite/widget/PoemWidgetProvider.kt)
- [图标原稿、预览与重生成说明](artwork/README.md)
- [架构边界](../.codestable/architecture/packages/jizhi-lite.md)与[诗文阅读领域规则](../.codestable/requirements/contexts/poetry-reading.md)
