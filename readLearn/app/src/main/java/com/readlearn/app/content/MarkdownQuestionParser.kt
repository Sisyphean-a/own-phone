package com.readlearn.app.content

/**
 * Flow: split by chapter/question headings, then keep prompt, feedback and hint separate.
 * Rule: malformed source stays visible; parser never invents an option or an answer.
 */
class MarkdownQuestionParser {
    private enum class Section { PROMPT, EXPLANATION, ANSWER, HINT }

    private data class Draft(
        val chapter: String,
        val title: String,
        val body: MutableList<String> = mutableListOf(),
    )

    private val chapterHeading = Regex("^###\\s+(.+)$")
    private val questionHeading = Regex("^####\\s+(.+)$")
    private val subQuestionHeading = Regex("^#####\\s+(.+)$")
    private val optionLine = Regex("^-\\s*([A-H])(?:[.．、)]|\\s)\\s*(.+)$")
    private val answerLine = Regex("^(?:寻|爸)?答案\\s*(?:[:：]\\s*)?(?:是|为)?\\s*([A-H])\\s*[。.!！；;)]?$")

    fun parse(document: LearningDocument, markdown: String): List<LearningQuestion> {
        val questions = mutableListOf<LearningQuestion>()
        var chapter = "未分类"
        var draft: Draft? = null
        var index = 0
        // Flow: a #### heading whose next heading is ##### starts a material group; its body is
        // shared source text for the following ##### sub-questions instead of a question itself.
        var materialTitle: String? = null
        var materialLines = mutableListOf<String>()

        fun finishDraft() {
            val current = draft ?: return
            index += 1
            questions += parseDraft(document, index, current)
            draft = null
        }

        val lines = markdown.replace("\r\n", "\n").split('\n')
        lines.forEachIndexed { lineIndex, line ->
            when {
                chapterHeading.matches(line) -> {
                    finishDraft()
                    chapter = chapterHeading.matchEntire(line)?.groupValues?.get(1)?.trim().orEmpty()
                    materialTitle = null
                    materialLines = mutableListOf()
                }

                questionHeading.matches(line) -> {
                    finishDraft()
                    val title = questionHeading.matchEntire(line)?.groupValues?.get(1)?.trim().orEmpty()
                    if (isMaterialContainer(lines, lineIndex)) {
                        materialTitle = title
                        materialLines = mutableListOf()
                    } else {
                        materialTitle = null
                        materialLines = mutableListOf()
                        draft = Draft(chapter = chapter, title = title)
                    }
                }

                subQuestionHeading.matches(line) -> {
                    finishDraft()
                    val title = subQuestionHeading.matchEntire(line)?.groupValues?.get(1)?.trim().orEmpty()
                    val chapterName = materialTitle?.let { "$chapter · $it" } ?: chapter
                    val newDraft = Draft(chapter = chapterName, title = title)
                    if (materialLines.isNotEmpty()) {
                        newDraft.body += materialLines
                        newDraft.body += ""
                    }
                    draft = newDraft
                }

                draft != null -> draft?.body?.add(line)
                materialTitle != null -> materialLines += line
            }
        }
        finishDraft()
        return questions
    }

    private fun isMaterialContainer(lines: List<String>, headingIndex: Int): Boolean {
        for (j in headingIndex + 1 until lines.size) {
            val line = lines[j]
            return when {
                subQuestionHeading.matches(line) -> true
                chapterHeading.matches(line) || questionHeading.matches(line) -> false
                else -> continue
            }
        }
        return false
    }

    private fun parseDraft(document: LearningDocument, index: Int, draft: Draft): LearningQuestion {
        val sections = Section.values().associateWith { mutableListOf<String>() }.toMutableMap()
        var section = Section.PROMPT
        var answerKey: String? = null

        draft.body.forEach { rawLine ->
            val line = cleanLine(rawLine)
            when {
                isHeader(line, "解析") -> {
                    section = Section.EXPLANATION
                    appendHeaderContent(sections.getValue(section), line, "解析")
                }

                isHeader(line, "提示") -> {
                    section = Section.HINT
                    appendHeaderContent(sections.getValue(section), line, "提示")
                }

                answerLine.containsMatchIn(line) -> {
                    answerKey = answerLine.find(line)?.groupValues?.get(1)
                    section = Section.ANSWER
                }

                isHeader(line, "答案") -> {
                    section = Section.ANSWER
                    answerKey = answerLine.find(line)?.groupValues?.get(1)
                }

                section != Section.ANSWER -> sections.getValue(section) += rawLine
            }
        }

        val promptLines = sections.getValue(Section.PROMPT)
        val questionLines = mutableListOf<String>()
        val options = mutableListOf<AnswerOption>()
        var optionsStarted = false

        promptLines.forEach { rawLine ->
            val line = cleanLine(rawLine)
            if (line.isBlank()) {
                if (!optionsStarted) questionLines += ""
                return@forEach
            }

            val option = optionLine.matchEntire(line)
            if (option != null) {
                optionsStarted = true
                options += AnswerOption(option.groupValues[1], option.groupValues[2].trim())
            } else if (optionsStarted && options.isNotEmpty()) {
                val previous = options.removeAt(options.lastIndex)
                options += previous.copy(text = (previous.text + " " + line).trim())
            } else {
                questionLines += line
            }
        }

        val prompt = compactText(questionLines)
        val sourceKey = QuestionIdentity.sourceKey(document.id, draft.chapter, draft.title, prompt, options)
        val chapterId = document.id + ":" + draft.chapter
        return LearningQuestion(
            id = document.id + "-" + index.toString().padStart(3, '0'),
            sourceKey = sourceKey,
            documentId = document.id,
            chapter = draft.chapter,
            chapterId = chapterId,
            title = draft.title,
            prompt = prompt,
            options = options,
            answerKey = answerKey,
            explanation = compactText(sections.getValue(Section.EXPLANATION)),
            hint = compactText(sections.getValue(Section.HINT)),
        )
    }

    private fun isHeader(line: String, keyword: String): Boolean =
        line == keyword || line.startsWith("$keyword:") || line.startsWith("$keyword：")

    private fun appendHeaderContent(target: MutableList<String>, line: String, keyword: String) {
        val content = line.removePrefix(keyword).removePrefix(":").removePrefix("：").trim()
        if (content.isNotEmpty()) target += content
    }

    private fun cleanLine(rawLine: String): String = rawLine
        .trim()
        .removePrefix(">")
        .trim()
        .replace("**", "")
        .replace("`", "")

    private fun compactText(lines: List<String>): String = lines
        .map(::cleanLine)
        .joinToString("\n")
        .replace(Regex("\\n{3,}"), "\\n\\n")
        .trim()
}
