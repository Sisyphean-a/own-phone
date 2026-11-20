package com.readlearn.app.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownQuestionParserTest {
    private val parser = MarkdownQuestionParser()

    @Test
    fun parsesPromptOptionsExplanationAnswerAndHint() {
        val source = """
            # 题库
            ### 第一章 政治
            #### 1.（2020年）

            题干第一行
            题干第二行

            - A. 选项一
            - B. 选项二

            > **解析**：这是解析。
            > 第二行。

            **答案：B**

            > **提示**：先看题干关键词。
        """.trimIndent()

        val question = parser.parse(LearningDocument.UPPER, source).single()

        assertEquals("第一章 政治", question.chapter)
        assertEquals("upper", question.documentId)
        assertEquals(64, question.sourceKey.length)
        assertEquals("题干第一行\n题干第二行", question.prompt)
        assertEquals(listOf("A", "B"), question.options.map(AnswerOption::key))
        assertEquals("选项二", question.options[1].text)
        assertEquals("B", question.answerKey)
        assertEquals("这是解析。\n第二行。", question.explanation)
        assertEquals("先看题干关键词。", question.hint)
    }

    @Test
    fun materialGroupBecomesChapterAndSharesSourceTextAcrossSubQuestions() {
        val source = """
            ### 第一章 文字材料
            #### 一、（2018年国考）
            根据以下资料，回答1-2题。某省2017年粮食产量100万吨。
            ##### 1.
            2017年该省粮食产量比上年增加多少？
            - A. 10万吨
            - B. 20万吨
            > **解析**：资料第一段。
            **答案：A**
            ##### 2.
            2016年该省粮食产量约为多少？
            - A. 80万吨
            - B. 90万吨
            > **解析**：基期量计算。
            **答案：B**
            #### 二、（2017年国考）
            根据以下资料，回答1-1题。另一份独立资料。
            ##### 1.
            新资料下的题目
            - A. 一
            - B. 二
            > **解析**：解析。
            **答案：B**
        """.trimIndent()

        val questions = parser.parse(LearningDocument.LOWER, source)

        assertEquals(3, questions.size)
        assertEquals(listOf("1.", "2.", "1."), questions.map { it.title })
        assertEquals(
            listOf("第一章 文字材料 · 一、（2018年国考）", "第一章 文字材料 · 一、（2018年国考）", "第一章 文字材料 · 二、（2017年国考）"),
            questions.map { it.chapter },
        )
        assertTrue(questions[0].chapterId != questions[2].chapterId)
        questions.take(2).forEach { question ->
            assertTrue(question.prompt.startsWith("根据以下资料，回答1-2题。某省2017年粮食产量100万吨。"))
            assertEquals(listOf("A", "B"), question.options.map(AnswerOption::key))
        }
        assertTrue(questions[2].prompt.startsWith("根据以下资料，回答1-1题。另一份独立资料。"))
        assertEquals("A", questions[0].answerKey)
        assertEquals("B", questions[1].answerKey)
    }

    @Test
    fun preservesMalformedQuestionWithoutInventingOptionsOrAnswer() {
        val source = """
            ### 第九章 图形问题
            #### 1.
            题干排版不完整 1 B. 2 C
            > **解析**：保留这段原文。
            **答案：**
        """.trimIndent()

        val question = parser.parse(LearningDocument.LOWER, source).single()

        assertEquals("第九章 图形问题", question.chapter)
        assertTrue(question.prompt.contains("题干排版不完整"))
        assertTrue(question.options.isEmpty())
        assertNull(question.answerKey)
        assertEquals("保留这段原文。", question.explanation)
    }

    @Test
    fun supportsLooseAnswerMarker() {
        val source = """
            ### 第一章
            #### 1.
            题目
            - A. 一
            - B. 二
            > **解析**：解析
            寻答案 B
        """.trimIndent()

        val question = parser.parse(LearningDocument.UPPER, source).single()

        assertEquals("B", question.answerKey)
    }

    @Test
    fun proseAnswerSentenceDoesNotTruncateExplanation() {
        val source = """
            ### 第一章
            #### 1.
            题目
            - A. 一
            - B. 二
            > **解析**：本题的答案是 B，因为要看关键词。
            > 后续解析仍然需要保留。
            **答案：A**
            > **提示**：先排除明显错误项。
        """.trimIndent()

        val question = parser.parse(LearningDocument.UPPER, source).single()

        assertEquals("A", question.answerKey)
        assertTrue(question.explanation.contains("本题的答案是 B"))
        assertTrue(question.explanation.contains("后续解析仍然需要保留"))
        assertEquals("先排除明显错误项。", question.hint)
    }
}
