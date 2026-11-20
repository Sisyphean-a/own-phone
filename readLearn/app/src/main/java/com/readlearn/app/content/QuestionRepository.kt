package com.readlearn.app.content

import com.readlearn.app.database.ReadLearnDatabase
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Flow: bundled Markdown is discovered and fingerprinted, changed documents are parsed, then imported atomically.
 * Rule: a source path is stable document identity; absent future assets are not deleted from the accumulated database.
 */
class QuestionRepository(
    private val database: ReadLearnDatabase,
    private val source: AssetDocumentSource,
    private val parser: MarkdownQuestionParser = MarkdownQuestionParser(),
) {
    suspend fun importBundledDocuments(): ContentSnapshot = withContext(Dispatchers.IO) {
        val sources = source.readAll()
        val changed = sources.mapNotNull { sourceDocument ->
            val hash = sourceDocument.markdown.sha256()
            if (!database.documentNeedsUpdate(sourceDocument.descriptor, hash)) {
                null
            } else {
                ParsedDocument(sourceDocument, hash, parser.parse(sourceDocument.descriptor, sourceDocument.markdown))
            }
        }
        database.transaction {
            changed.forEach { parsed ->
                database.replaceDocumentInTransaction(parsed.source.descriptor, parsed.hash, parsed.questions)
            }
        }
        database.readContent()
    }

    suspend fun importDocument(sourceDocument: SourceDocument): ContentSnapshot = withContext(Dispatchers.IO) {
        val hash = sourceDocument.markdown.sha256()
        val questions = parser.parse(sourceDocument.descriptor, sourceDocument.markdown)
        if (database.documentNeedsUpdate(sourceDocument.descriptor, hash)) {
            database.replaceDocument(sourceDocument.descriptor, hash, questions)
        }
        database.readContent()
    }

    private data class ParsedDocument(
        val source: SourceDocument,
        val hash: String,
        val questions: List<LearningQuestion>,
    )

    private fun String.sha256(): String = MessageDigest
        .getInstance("SHA-256")
        .digest(toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}
