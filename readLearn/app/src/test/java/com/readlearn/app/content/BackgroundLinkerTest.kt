package com.readlearn.app.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundLinkerTest {
    private val questions = listOf(
        question("q-1", chapter = "第五章 资料分析", prompt = "2022年同比增长率为多少?"),
        question("q-2", chapter = "第五章 资料分析", prompt = "第三产业占比是多少?"),
        question("q-3", chapter = "第一章 文字材料", prompt = "同比增长在文段中如何体现?", documentId = "upper"),
    )

    private val documentLabels = mapOf("lower" to "下册", "upper" to "上册")

    @Test
    fun keywordMatchLinksOnlyInScopeQuestions() {
        val backgrounds = listOf(
            background(keywords = listOf("同比增长", "环比")),
        )

        val links = BackgroundLinker.buildLinks(questions, documentLabels, backgrounds)

        assertEquals(setOf("q-1"), links.keys)
        assertTrue("q-3" !in links)
    }

    @Test
    fun backgroundWithoutKeywordsLinksEveryInScopeQuestion() {
        val backgrounds = listOf(background(scope = "资料分析", keywords = emptyList()))

        val links = BackgroundLinker.buildLinks(questions, documentLabels, backgrounds)

        assertEquals(setOf("q-1", "q-2"), links.keys)
    }

    @Test
    fun documentLabelCanDefineScope() {
        val backgrounds = listOf(background(scope = "下册", keywords = listOf("增长")))

        val links = BackgroundLinker.buildLinks(questions, documentLabels, backgrounds)

        assertEquals(setOf("q-1"), links.keys)
    }

    private fun question(
        id: String,
        chapter: String,
        prompt: String,
        documentId: String = "lower",
    ) = LearningQuestion(
        id = id,
        sourceKey = "key-$id",
        documentId = documentId,
        chapter = chapter,
        chapterId = "lower:$chapter",
        title = "",
        prompt = prompt,
        options = emptyList(),
        answerKey = null,
        explanation = "",
        hint = "",
    )

    private fun background(scope: String = "资料分析", keywords: List<String>) = ParsedBackground(
        background = LearningBackground(
            id = "bg-test",
            topic = "测试背景",
            body = "正文",
            sourceLabel = "来源",
            sourceUrl = "https://example.com",
        ),
        scope = scope,
        keywords = keywords,
    )
}
