# 李跳跳

`package:litiaotiao-rebuild` · `litiaotiao-rebuild/` · 独立 Android 应用。下列是同一 Gradle `:app` 内的职责边界，不是单独的工作区包。

- **规则引擎**：[RuleStore](../../../litiaotiao-rebuild/app/src/main/java/engine/RuleStore.java)读取和合并规则，不持有无障碍节点。规则存储与匹配语义见[普通广告跳过](../../requirements/contexts/ad-skipping.md)。
- **无障碍派发**：[LttService](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/LttService.java)组织窗口事件、任务与使用记录轮询；普通链路由 [NodeMatcher](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/NodeMatcher.java)匹配节点。另见[微信小程序开屏广告](../../requirements/contexts/wechat-mini-ad.md)。
- **运行时状态**：[RuntimeState](../../../litiaotiao-rebuild/app/src/main/java/runtime/RuntimeState.java)归属应用进程内，不是落盘规则或跨应用共享存储。
- **设置和授权**：常规设置和手动授权与 [Root 辅助入口](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/root/RootActivity.java)分开。Root 入口只有实际确认 UID 0 才显示；它不替代无障碍、不开机自动修复。系统电池白名单不替代厂商保活设置。
