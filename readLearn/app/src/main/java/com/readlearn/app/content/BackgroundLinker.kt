package com.readlearn.app.content

/**
 * Flow: match each parsed background's scope and keywords against question text to materialize per-question links.
 * Rule: a question is linked only when it is in the background scope and its text contains a keyword;
 * a background without keywords links every in-scope question; an out-of-scope question never matches.
 */
object BackgroundLinker {

    fun buildLinks(
        questions: List<LearningQuestion>,
        documentLabels: Map<String, String>,
        backgrounds: List<ParsedBackground>,
    ): Map<String, List<String>> {
        val links = linkedMapOf<String, MutableSet<String>>()
        questions.forEach { question ->
            val documentLabel = documentLabels[question.documentId].orEmpty()
            val searchText = "${question.title}\n${question.prompt}"
            backgrounds.forEach { background ->
                if (!inScope(background.scope, question, documentLabel)) return@forEach
                val matches = background.keywords.isEmpty() || background.keywords.any { searchText.contains(it) }
                if (matches) {
                    links.getOrPut(question.id) { linkedSetOf() } += background.background.id
                }
            }
        }
        return links.mapValues { (_, ids) -> ids.toList() }
    }

    private fun inScope(scope: String, question: LearningQuestion, documentLabel: String): Boolean =
        scope.isBlank() || question.chapter.contains(scope) || documentLabel.contains(scope)
}
