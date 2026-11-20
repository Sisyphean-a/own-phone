# 离线图鉴

`context:offline-encyclopedia` · 本上下文拥有玩家可读的语义目录、搜索、详情和个人连续性；活动包是否可读由[内容数据包](content-package.md)决定。

- **图鉴分类**由应用目录配置和活动包实际提供的类型共同决定，不直接曝光原始 `entity_type`。**图鉴条目**以 `<entity_type>:<official-source-id>` 为**稳定实体 ID**，供列表、搜索、详情、收藏和历史使用。
- **事实状态**区分固定信息、条件信息、动态规则、未知、暂未收录、不适用。动态规则说明如何求值，不宣称玩家当前存档的结果；未知是证据不足或冲突，暂未收录是当前包未提供，不适用是该分类没有此概念；不得由空值、布尔值或哨兵数值猜测。
- **获得方式**包含购买来源、制作、掉落、奖励与采集；**购买价**是适用条件下商店的金币报价，非金币支付是**兑换成本**，玩家售出所得是**出售价格**。**制作条件**、**加工规则**、**升级条件**分别陈述，不用“合成条件”混称。
- **关系目标**可以跳转、显示可读文本或显示“关联内容暂未收录”。详情保留该条目自己的关系，不重复展示可在对方条目查到的反向区块。村民原始日程和礼物记录由村民条目聚合，不是普通浏览条目；日程按季节、日期和适用条件表达。
- **个人记录**即收藏、浏览历史与最近搜索，保存在独立用户库。切换活动包时按稳定实体 ID 恢复收藏及历史；暂时无匹配的记录不是被删除。最近搜索使用标准化查询键。

锚点：[WikiCatalogueModels](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/model/WikiCatalogueModels.kt)、[Schema5WikiCatalogue](../../../valley-dex/app/src/main/java/com/example/stardewoffline/data/wiki/Schema5WikiCatalogue.kt)、[UserDatabase](../../../valley-dex/app/src/main/java/com/example/stardewoffline/core/database/user/UserDatabase.kt)。
