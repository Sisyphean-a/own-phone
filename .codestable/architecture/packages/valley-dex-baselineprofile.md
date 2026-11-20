# Valley Dex 性能验证

`package:valley-dex-baselineprofile` · `valley-dex/baselineprofile/`。

- [模块配置](../../../valley-dex/baselineprofile/build.gradle.kts)的目标是本工程的 `:app`。依赖方向为性能测试模块 → [Valley Dex 应用](valley-dex.md)，不承接应用的运行时规则。
- [CatalogueJourney](../../../valley-dex/baselineprofile/src/main/java/com/example/stardewoffline/baselineprofile/CatalogueJourney.kt)组织图鉴交互，[BaselineProfileGenerator](../../../valley-dex/baselineprofile/src/main/java/com/example/stardewoffline/baselineprofile/BaselineProfileGenerator.kt)与 [CatalogueMacrobenchmark](../../../valley-dex/baselineprofile/src/main/java/com/example/stardewoffline/baselineprofile/CatalogueMacrobenchmark.kt)分别生成基线和测量性能。
- 改测量配置只读本页；改图鉴场景时按需读[离线图鉴](../../requirements/contexts/offline-encyclopedia.md)查对应业务语义。
