package com.readlearn.app.content

import java.security.MessageDigest

object QuestionIdentity {
    data class ExistingQuestion(
        val id: String,
        val sourceKey: String,
        val chapter: String,
        val title: String,
    )

    fun sourceKey(
        documentId: String,
        chapter: String,
        title: String,
        prompt: String,
        options: List<AnswerOption>,
    ): String = fingerprint {
        appendField(documentId)
        appendField(chapter)
        appendField(title)
        appendField(prompt)
        options.forEach { option ->
            appendField(option.key)
            appendField(option.text)
        }
    }

    /**
     * Rule: exact source content takes precedence; a unique chapter and title preserves progress when content is revised.
     */
    fun matchExistingQuestionIds(
        questions: List<LearningQuestion>,
        existing: List<ExistingQuestion>,
    ): List<String?> {
        val existingBySourceKey = existing.groupBy(ExistingQuestion::sourceKey)
        val existingByHeading = existing.groupBy { headingKey(it.chapter, it.title) }
        val incomingHeadingCounts = questions.groupingBy { headingKey(it.chapter, it.title) }.eachCount()
        val usedIds = mutableSetOf<String>()

        return questions.map { question ->
            val sourceMatch = existingBySourceKey[question.sourceKey]
                ?.firstOrNull { it.id !in usedIds }
            val headingKey = headingKey(question.chapter, question.title)
            val headingMatch = existingByHeading[headingKey]
                ?.singleOrNull()
                ?.takeIf { incomingHeadingCounts.getValue(headingKey) == 1 && it.id !in usedIds }
            (sourceMatch ?: headingMatch)?.id?.also { usedIds += it }
        }
    }

    private fun headingKey(chapter: String, title: String): String = fingerprint {
        appendField(chapter.normalized())
        appendField(title.normalized())
    }

    private fun fingerprint(block: StringBuilder.() -> Unit): String = MessageDigest
        .getInstance("SHA-256")
        .digest(buildString(block).toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    private fun String.normalized(): String = trim().replace(Regex("\\s+"), " ")

    private fun StringBuilder.appendField(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        append(bytes.size)
        append(':')
        append(value)
    }
}
