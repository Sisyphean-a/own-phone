# ReadLearn

`package:readlearn` · `readLearn/` · 独立离线学习应用。

- [应用入口](../../../readLearn/app/src/main/java/com/readlearn/app/ui/ReadLearnApp.kt)和 [LearningViewModel](../../../readLearn/app/src/main/java/com/readlearn/app/LearningViewModel.kt)编排阅读、练习和进度，领域规则见[学习体验](../../requirements/contexts/learning-experience.md)。
- [导入资产](../../../readLearn/app/src/main/assets/)经 [MarkdownQuestionParser](../../../readLearn/app/src/main/java/com/readlearn/app/content/MarkdownQuestionParser.kt) 和导入层写入 [ReadLearnDatabase](../../../readLearn/app/src/main/java/com/readlearn/app/database/ReadLearnDatabase.kt)。来源、材料组和题目身份见[学习内容](../../requirements/contexts/learning-content.md)。
- [ProgressRepository](../../../readLearn/app/src/main/java/com/readlearn/app/progress/ProgressRepository.kt) 管理本地进度表与旧版 DataStore 迁移。SQLite 同一文件容纳题库和进度，但题库导入与用户学习结果有不同的写入边界。
