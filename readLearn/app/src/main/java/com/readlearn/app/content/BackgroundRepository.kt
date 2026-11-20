package com.readlearn.app.content

import com.readlearn.app.database.ReadLearnDatabase
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Flow: bundled background assets are parsed, linked to questions, then imported atomically.
 * Rule: link rows are rebuilt from the current sources on every content change; question content stays untouched.
 */
class BackgroundRepository(
    private val database: ReadLearnDatabase,
    private val source: AssetDocumentSource,
    private val parser: BackgroundParser = BackgroundParser(),
) {
    suspend fun importBundledBackgrounds(): ContentSnapshot = withContext(Dispatchers.IO) {
        val parsed = source.readBackgrounds().flatMap { parser.parse(it.markdown) }
        val content = database.readContent()
        val documentLabels = content.documents.associate { it.id to it.label }
        val links = BackgroundLinker.buildLinks(content.questions, documentLabels, parsed)
        database.transaction {
            database.replaceBackgroundsInTransaction(parsed.map { it.background }, links)
        }
        ContentSnapshot(
            documents = content.documents,
            questions = content.questions,
            backgrounds = database.readBackgrounds(),
            questionBackgrounds = database.readQuestionBackgroundIds(),
        )
    }

    private fun String.sha256(): String = MessageDigest
        .getInstance("SHA-256")
        .digest(toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}
