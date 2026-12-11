# 架构索引

| 改动路径（相对仓库根） | 范围 | 构建 / 代码入口 |
| --- | --- | --- |
| 根配置、仓库组织、项目记忆 | `workspace` | [README.md](../../README.md)、本页、[领域地图](../requirements/CONTEXT.md) |
| `readLearn/` | [package:readlearn](packages/readlearn.md) | [settings.gradle.kts](../../readLearn/settings.gradle.kts)、[应用模块](../../readLearn/app/) |
| `TaskTrigger/` | [package:tasktrigger](packages/tasktrigger.md) | [settings.gradle.kts](../../TaskTrigger/settings.gradle.kts)、[应用模块](../../TaskTrigger/app/) |
| `valley-dex/`（不含下行） | [package:valley-dex](packages/valley-dex.md) | [settings.gradle.kts](../../valley-dex/settings.gradle.kts)、[应用模块](../../valley-dex/app/) |
| `valley-dex/baselineprofile/` | [package:valley-dex-baselineprofile](packages/valley-dex-baselineprofile.md) | [模块配置](../../valley-dex/baselineprofile/build.gradle.kts)、[代码](../../valley-dex/baselineprofile/src/) |
| `litiaotiao-rebuild/` | [package:litiaotiao-rebuild](packages/litiaotiao-rebuild.md) | [settings.gradle](../../litiaotiao-rebuild/settings.gradle)、[应用模块](../../litiaotiao-rebuild/app/) |
| `jizhi-lite/` | [package:jizhi-lite](packages/jizhi-lite.md) | [settings.gradle.kts](../../jizhi-lite/settings.gradle.kts)、[应用模块](../../jizhi-lite/app/) |
| `syncclipboard-mobile/` | [package:syncclipboard-mobile](packages/syncclipboard-mobile.md) | [settings.gradle.kts](../../syncclipboard-mobile/settings.gradle.kts)、[应用模块](../../syncclipboard-mobile/app/) |

## 工作区边界

根目录是单 Git 仓库，不是根 Gradle 工程。六个应用目录各自持有 Gradle Wrapper、设置和依赖配置，各自构建；`valley-dex/baselineprofile/` 是 Valley Dex 工程内的性能模块，不算独立应用。没有跨应用运行时依赖、共享存储或统一发布流程。

根配置变更只读工作区入口；包内变更由上表定位包页，再按[领域地图](../requirements/CONTEXT.md)选择上下文。
