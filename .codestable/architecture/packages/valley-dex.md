# Valley Dex 应用

`package:valley-dex` · `valley-dex/app/` 及其根构建与读者文档。

- [DataPackageManager](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/datapackage/DataPackageManager.kt) 编排外部 `.svdata` 接纳、校验与内容库切换。[ContentDatabaseManager](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/database/content/ContentDatabaseManager.kt)管理只读内容连接；[AppPreferencesRepository](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/datastore/AppPreferencesRepository.kt)持久化活动包指针。发布与回滚契约见[内容数据包](../../requirements/contexts/content-package.md)。
- [Schema5ContentRepository](../../../valley-dex/app/src/main/java/com/example/stardewoffline/data/Schema5ContentRepository.kt)消费内容包，[Schema5WikiCatalogue](../../../valley-dex/app/src/main/java/com/example/stardewoffline/data/wiki/Schema5WikiCatalogue.kt)向图鉴提供语义查询，[MainActivity](../../../valley-dex/app/src/main/java/com/example/stardewoffline/MainActivity.kt)为 Android 入口。词义和降级规则见[离线图鉴](../../requirements/contexts/offline-encyclopedia.md)。
- [UserDatabase](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/database/user/UserDatabase.kt) 是独立可写的个人数据边界；用户记录不可写回可替换的内容库。
