# 普通广告跳过

`context:ad-skipping` · 本上下文拥有普通应用的节点匹配和落盘规则；[微信小程序开屏广告](wechat-mini-ad.md)不共用该匹配链路。

- **内置规则**是**默认规则**的来源之一。**用户规则**是对应用的覆盖。合并后的**应用规则**才生效：数组取并集，标量以用户值为准，非法用户规则不落盘。
- **匹配方式**为关键字、文本列表、**布局指纹**（`DOCC`）和**弹窗规则**（`popup_rules`），可同时启用。`task_type` 只控制前两种。弹窗规则要求并列条件全部满足才执行动作，动作可以是节点、坐标或返回键。
- **点击方式**（`click_way`）0 为节点、1 为手势、2 为返回键；未设置时依序尝试可点击祖先、坐标、手势。规则提供的绝对坐标不按屏幕缩放。
- **白名单模式**（`whitelist_all_apps`）改变应用跳过开关的缺省值；**节点排除名单**（`node_whitelist`）则排除特定 ID 或文本。两者不可互换。
- 规则键本身是存量配置契约；例如资源 `layout_paths` 的值仍须为 `DOCC`。文本表达式的 `=`、`+`、`-` 分别先做精确、前缀和后缀匹配，未命中仍回退到子串。

锚点：[RuleStore](../../../litiaotiao-rebuild/app/src/main/java/engine/RuleStore.java)、[NodeMatcher](../../../litiaotiao-rebuild/app/src/main/java/hello/litiaotiao/app/NodeMatcher.java)。
