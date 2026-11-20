# 微信小程序开屏广告

`context:wechat-mini-ad` · 本上下文拥有**前台小程序**识别和**广告帧**判定。目标窗口无法由节点树或窗口事件可靠获得，不能套用[普通广告跳过](ad-skipping.md)的匹配结论。

- 使用记录识别小程序进入前台，截图确认广告帧，检测后由手势关闭。前台小程序不是普通链路的“当前窗口应用”；过期或重复的进入事件不应触发新的任务。
- **广告帧**目前限定为左上方单行「跳过」的布局，要求连续两帧特征一致。像素阈值以参考屏幕样本调校，复杂背景或对比不足应漏判而不是误点。
- 触发不等于立即点击：手势受广告出现后初始屏蔽期约束，点击后**回看**验证广告是否仍在，补点次数有限。实测和调参依据见[微信小程序广告文档](../../../litiaotiao-rebuild/docs/WECHAT-MINI-AD.md)。

锚点：[LttService](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/LttService.java)、[WeChatAdTask](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/task/WeChatAdTask.java)、[AdFrameDetector](../../../litiaotiao-rebuild/app/src/main/java/engine/AdFrameDetector.java)。
