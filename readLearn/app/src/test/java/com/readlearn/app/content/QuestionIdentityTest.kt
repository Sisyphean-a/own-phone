package com.readlearn.app.content

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestionIdentityTest {
    private val documentId = "upper"
    private val options = listOf(AnswerOption("A", "选项一"))

    @Test
    fun structuredIdentityDoesNotCollideOnDelimiterCharacters() {
        val first = QuestionIdentity.sourceKey(documentId, "章|节", "标题", "题干", options)
        val second = QuestionIdentity.sourceKey(documentId, "章", "节|标题", "题干", options)

        assertNotEquals(first, second)
    }

    @Test
    fun optionsArePartOfQuestionIdentity() {
        val first = QuestionIdentity.sourceKey(documentId, "章节", "标题", "题干", options)
        val second = QuestionIdentity.sourceKey(
            documentId,
            "章节",
            "标题",
            "题干",
            listOf(AnswerOption("A", "不同选项")),
        )

        assertNotEquals(first, second)
        assertEquals(first, QuestionIdentity.sourceKey(documentId, "章节", "标题", "题干", options))
    }

    @Test
    fun editedQuestionKeepsItsIdWhenChapterAndTitleStayUnique() {
        val updated = question(
            chapter = "常识判断",
            title = "12.（模拟题）",
            sourceKey = "updated-content",
        )

        val matched = QuestionIdentity.matchExistingQuestionIds(
            questions = listOf(updated),
            existing = listOf(
                QuestionIdentity.ExistingQuestion(
                    id = "upper-stable-id",
                    sourceKey = "old-content",
                    chapter = "常识判断",
                    title = "12.（模拟题）",
                ),
            ),
        )

        assertEquals(listOf("upper-stable-id"), matched)
    }

    @Test
    fun duplicatedChapterAndTitleDoesNotReuseAnAmbiguousId() {
        val first = question(chapter = "资料分析", title = "1.（模拟题）", sourceKey = "first")
        val second = question(chapter = "资料分析", title = "1.（模拟题）", sourceKey = "second")

        val matched = QuestionIdentity.matchExistingQuestionIds(
            questions = listOf(first, second),
            existing = listOf(
                QuestionIdentity.ExistingQuestion(
                    id = "existing-id",
                    sourceKey = "old-content",
                    chapter = "资料分析",
                    title = "1.（模拟题）",
                ),
            ),
        )

        assertEquals(listOf(null, null), matched)
    }

    private fun question(chapter: String, title: String, sourceKey: String) = LearningQuestion(
        id = "",
        sourceKey = sourceKey,
        documentId = documentId,
        chapter = chapter,
        chapterId = "$documentId:$chapter",
        title = title,
        prompt = "题干",
        options = options,
        answerKey = "A",
        explanation = "解析",
        hint = "提示",
    )
}
