package com.readlearn.app.progress

/**
 * Rule: progress stores identifiers only; question content remains owned by the SQLite question tables.
 */
data class ProgressState(
    val completedIds: Set<String> = emptySet(),
    val wrongIds: Set<String> = emptySet(),
    val lastQuestionId: String? = null,
) {
    fun afterAnswer(questionId: String, correct: Boolean): ProgressState = copy(
        completedIds = completedIds + questionId,
        wrongIds = if (correct) wrongIds - questionId else wrongIds + questionId,
    )

    fun afterRead(questionId: String): ProgressState = copy(
        completedIds = completedIds + questionId,
    )

    fun restoreMissingFrom(previous: ProgressState): ProgressState {
        val currentIds = completedIds + wrongIds
        return copy(
            completedIds = completedIds + (previous.completedIds - currentIds),
            wrongIds = wrongIds + (previous.wrongIds - currentIds),
            lastQuestionId = lastQuestionId ?: previous.lastQuestionId,
        )
    }

    fun intersect(validIds: Set<String>): ProgressState = copy(
        completedIds = completedIds intersect validIds,
        wrongIds = wrongIds intersect validIds,
        lastQuestionId = lastQuestionId?.takeIf(validIds::contains),
    )
}
