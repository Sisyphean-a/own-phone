# 学习内容

`context:learning-content` · 本上下文拥有题库结构、题目身份和背景来源；练习与进度归[学习体验](learning-experience.md)。

- **导入源**是应用的 [Markdown 资产](../../../readLearn/app/src/main/assets/)（`upper.md`、`lower.md`）；SQLite 是运行时题库事实源。导入按资产相对路径识别文档，内容哈希不变时不重导；文档缺失不自动删除既有文档。专用 `backgrounds/` 不作为题库文档扫描。
- **材料组**不是题目：`###` 为章节，`####` 通常为题目；其下有 `#####` 子题时，`####` 是材料组，每道子题独立计题并继承材料正文。选项只从题干区识别，答案、解析和提示独立保存。缺失内容保留空值。段内不引入排版软换行，表格、竖排公式等语义分行保留。
- **稳定题目 ID**优先按文档、章节、标题、题干和选项生成的 source key 保留；内容修订只有章节和标题匹配唯一时才沿用 ID。失去匹配的旧题及关联进度随文档同步清理。
- **前置背景**是题目可以复用的、有来源的知识，不从题目或解析反推事实。题目引用的法律或资料若无法核验且失去作答依据，从导入源移除并保留原书题号（允许跳号）。

锚点：[MarkdownQuestionParser](../../../readLearn/app/src/main/java/com/readlearn/app/content/MarkdownQuestionParser.kt)、[ReadLearnDatabase](../../../readLearn/app/src/main/java/com/readlearn/app/database/ReadLearnDatabase.kt)。
