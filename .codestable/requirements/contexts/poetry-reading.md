---
scope: context:poetry-reading
code-paths:
  - jizhi-lite/app/src/main/java/app/jizhi/lite
  - jizhi-lite/tools/build_data.py
---

# 诗文阅读

几枝 Lite 的离线诗文检索、阅读，以及桌面每日一句；不与题库学习或图鉴内容包共享语义。

## 通用语言

**篇目**：具有独立 ID 的诗文，包含篇名、朝代、作者、正文和可选译文。

**作者**：具有姓名和简介的独立记录；检索结果用于浏览简介，没有独立作者详情入口。

**名句**：具有文字和出处的摘句，可通过 `workId` 关联一个篇目；关联在数据生成期确定。

**每日一句**：当前日期下应用与全部桌面小组件共用的名句状态；手动“换一句”会更新当天状态。

## 稳定规则

- 篇目搜索先分出篇名命中，再分出作者或朝代命中，同一篇目只出现一次。作者搜索将精确姓名和姓名包含归入“作者”，其余简介命中归入“简介提及”。空查询展示相应完整列表。
- 详情允许没有译文；无译文时隐藏译文区域。小组件按篇目 ID 跳转，无法关联时显示未找到状态，不任意选择其他篇目。
- 每日默认名句按本地日期和名句总数确定；手动换句在多条名句时避开当前下标，并使全部小组件共享更新后的状态。同一天的手动结果持续到日期变化或再次换句。
- 篇目、作者、名句和字体随应用内置，阅读及检索不依赖网络或外部内容包。

依据：[离线仓库](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/data/Repository.kt)、[名句状态](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/widget/QuoteStore.kt)、[详情](../../../jizhi-lite/app/src/main/java/app/jizhi/lite/DetailActivity.kt)。
