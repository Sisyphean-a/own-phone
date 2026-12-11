# SyncClipboard Android

`package:syncclipboard-mobile` · `syncclipboard-mobile/` · 独立 Kotlin / Jetpack Compose Android 应用；使用本目录的 Gradle Wrapper 构建。不在本仓实现服务端，构建和运行不依赖旧 React Native 工程。功能边界见[剪贴板传输](../../requirements/contexts/clipboard-transfer.md)。

- **线上协议**：[SyncProtocol](../../../syncclipboard-mobile/app/src/main/java/app/ownphone/syncclipboard/SyncProtocol.kt)集中实现 SyncClipboard Basic 认证和当前 Profile 的 HTTP 契约。附件按当前 Profile 的身份取回并核验哈希，不按最近同名文件取回。不跟随重定向，不放宽 TLS 校验；HTTP 只在用户明确填写 HTTP 地址时使用。
- **系统入口**：[AndroidEntries](../../../syncclipboard-mobile/app/src/main/java/app/ownphone/syncclipboard/AndroidEntries.kt)的磁贴进入未导出的 Activity，取得焦点后才读取手机剪贴板；导出的分享入口只使用显式文本或对方明确授权的内容 URI，不读取手机剪贴板或转发外来 Intent。没有后台服务或 Root 权限链路。
- **本机存储**：[Transfers](../../../syncclipboard-mobile/app/src/main/java/app/ownphone/syncclipboard/Transfers.kt)在成功传输后将记录写入本机 SQLite，附件只在需要时经文件提供器授予读取权限。连接凭证由 Android Keystore 加密并与服务器地址绑定；凭证和历史均排除在备份与设备迁移之外。
