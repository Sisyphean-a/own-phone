# own-phone

六个独立 Android 应用共用一个 Git 仓库。用 Android Studio 打开目标应用目录（不是仓库根目录），或在该目录运行自己的 Gradle Wrapper。

| 打开目录 | 应用与文档 |
| --- | --- |
| [`readLearn/`](readLearn/) | [ReadLearn](readLearn/README.md)：离线题库与学习 |
| [`TaskTrigger/`](TaskTrigger/) | TaskTrigger：设备上的定时任务 |
| [`valley-dex/`](valley-dex/) | [Valley Dex](valley-dex/README.md)：星露谷离线图鉴 |
| [`litiaotiao-rebuild/`](litiaotiao-rebuild/) | [李跳跳](litiaotiao-rebuild/README.md)：Android 广告跳过 |
| [`jizhi-lite/`](jizhi-lite/) | [几枝 Lite](jizhi-lite/README.md)：离线诗文、作者检索与每日一句桌面小组件 |
| [`syncclipboard-mobile/`](syncclipboard-mobile/) | SyncClipboard：与电脑手动互传剪贴板 |

例如在 Windows PowerShell 从仓库根目录构建 ReadLearn 的调试版：

```powershell
cd readLearn
.\gradlew.bat :app:assembleDebug
```

构建需配置 Android SDK；机器专属的 `local.properties` 不入库。维护者从根目录的 [项目记忆](.codestable/attention.md) 按包定位架构和领域规则。
