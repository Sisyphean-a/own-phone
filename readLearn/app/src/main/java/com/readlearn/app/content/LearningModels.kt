package com.readlearn.app.content

data class LearningDocument(
    val id: String,
    val label: String,
    val sourcePath: String,
    val sortOrder: Int,
) {
    companion object {
        val UPPER = LearningDocument("upper", "上册", "upper.md", 0)
        val LOWER = LearningDocument("lower", "下册", "lower.md", 1)
    }
}

data class SourceDocument(
    val descriptor: LearningDocument,
    val markdown: String,
)

data class ContentSnapshot(
    val documents: List<LearningDocument>,
    val questions: List<LearningQuestion>,
    val backgrounds: List<LearningBackground> = emptyList(),
    val questionBackgrounds: Map<String, List<String>> = emptyMap(),
)

data class AnswerOption(
    val key: String,
    val text: String,
)

data class LearningQuestion(
    val id: String,
    val sourceKey: String,
    val documentId: String,
    val chapter: String,
    val chapterId: String,
    val title: String,
    val prompt: String,
    val options: List<AnswerOption>,
    val answerKey: String?,
    val explanation: String,
    val hint: String,
) {
    val isPracticeReady: Boolean
        get() = options.isNotEmpty()
}

data class ChapterSummary(
    val id: String,
    val documentId: String,
    val name: String,
    val questionCount: Int,
    val completedCount: Int,
)

/**
 * Rule: a background is a reusable, source-backed knowledge unit; facts must trace to the recorded source.
 */
data class LearningBackground(
    val id: String,
    val topic: String,
    val body: String,
    val sourceLabel: String,
    val sourceUrl: String,
)

/**
 * Rule: a parsed background carries its own linking scope and keywords; links are materialized per question at import time.
 */
data class ParsedBackground(
    val background: LearningBackground,
    val scope: String,
    val keywords: List<String>,
)
