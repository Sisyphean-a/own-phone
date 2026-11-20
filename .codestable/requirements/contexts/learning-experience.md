# 学习体验

`context:learning-experience` · 本上下文拥有学习闭环与进度语义；题目结构和背景来源归[学习内容](learning-content.md)。

- **重新学习**是在答题前可选地查看本题关联的前置背景；用户也可直接答题。只看背景不更新进度，应用不判断或记录“掌握程度”。
- **练习**按题目进行，提交后才展示结果、标准答案、解析与提示。缺少可识别选项、答案或解析时转为**阅读模式**，不生成缺失内容。
- **已完成**表示提交答案或标为已读，不等于答对。**错题**是复习集合，答错进入，之后答对移出；已完成题可以重练。**清空学习进度**重置完成、错题和最近题目，不删除题库。
- 进度按题目 ID 与当前题库对齐。旧 DataStore 只供迁移与一次补缺恢复；旧顺序 ID 只有在已知题库指纹核对通过后才映射。

锚点：[LearningViewModel](../../../readLearn/app/src/main/java/com/readlearn/app/LearningViewModel.kt)、[ProgressRepository](../../../readLearn/app/src/main/java/com/readlearn/app/progress/ProgressRepository.kt)。
