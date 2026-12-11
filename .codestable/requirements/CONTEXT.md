# 领域地图

工作区没有共同的业务语言或跨应用数据契约。下列范围按术语与规则的语义所有者划分；包只负责实现。

| 语义范围 | 实现包 | 何时加载 |
| --- | --- | --- |
| [context:learning-content](contexts/learning-content.md) | [readlearn](../architecture/packages/readlearn.md) | Markdown 导入、题目/材料组、稳定题目 ID、前置背景 |
| [context:learning-experience](contexts/learning-experience.md) | [readlearn](../architecture/packages/readlearn.md) | 阅读/练习、重新学习、已完成、错题、清空进度 |
| [context:scheduled-task](contexts/scheduled-task.md) | [tasktrigger](../architecture/packages/tasktrigger.md) | 固定时间/倒计时、执行资格与权限、执行日志 |
| [context:content-package](contexts/content-package.md) | [valley-dex](../architecture/packages/valley-dex.md) | `.svdata`、schema 5、活动包、校验、切换与回滚 |
| [context:offline-encyclopedia](contexts/offline-encyclopedia.md) | [valley-dex](../architecture/packages/valley-dex.md)；[valley-dex-baselineprofile](../architecture/packages/valley-dex-baselineprofile.md) 仅覆盖性能场景 | 玩家事实、语义目录、搜索、详情和个人连续性；性能模块仅在场景依赖图鉴语义时加载本页 |
| [context:ad-skipping](contexts/ad-skipping.md) | [litiaotiao-rebuild](../architecture/packages/litiaotiao-rebuild.md) | 普通应用的节点匹配、默认规则、用户规则与弹窗规则 |
| [context:wechat-mini-ad](contexts/wechat-mini-ad.md) | [litiaotiao-rebuild](../architecture/packages/litiaotiao-rebuild.md) | 前台小程序、截图识别、广告帧与回看 |
| [context:poetry-reading](contexts/poetry-reading.md) | [jizhi-lite](../architecture/packages/jizhi-lite.md) | 篇目、作者、名句关联、每日一句与桌面小组件 |
| [context:clipboard-transfer](contexts/clipboard-transfer.md) | [syncclipboard-mobile](../architecture/packages/syncclipboard-mobile.md) | 手动传输、远端剪贴板与本机历史的边界 |
