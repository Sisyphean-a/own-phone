package com.readlearn.app.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Flow: discover every Markdown asset, read it once, then hand the source document to the database importer.
 * Rule: an asset path is the document identity; adding a new Markdown asset therefore adds a new database document.
 */
class AssetDocumentSource(private val context: Context) {

    /**
     * Flow: background assets live under their own root so the question importer never sees them.
     */
    suspend fun readBackgrounds(): List<SourceDocument> = withContext(Dispatchers.IO) {
        discoverMarkdownPaths(BACKGROUND_ROOT.trimEnd('/'))
            .sorted()
            .map { path ->
                val markdown = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
                SourceDocument(
                    LearningDocument(id = path, label = path, sourcePath = path, sortOrder = 0),
                    markdown,
                )
            }
    }

    suspend fun readAll(): List<SourceDocument> = withContext(Dispatchers.IO) {
        discoverMarkdownPaths()
            .filterNot { it.startsWith(BACKGROUND_ROOT) }
            .sortedWith(compareBy<String> { sortOrder(it) }.thenBy { it })
            .mapIndexed { index, path ->
                val descriptor = descriptor(path, index)
                val markdown = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
                SourceDocument(descriptor, markdown)
            }
    }

    private fun discoverMarkdownPaths(prefix: String = ""): List<String> {
        val children = context.assets.list(prefix).orEmpty()
        if (children.isEmpty()) {
            return if (prefix.endsWith(".md", ignoreCase = true)) listOf(prefix) else emptyList()
        }
        return children.flatMap { child ->
            val path = if (prefix.isEmpty()) child else "$prefix/$child"
            discoverMarkdownPaths(path)
        }
    }

    private fun descriptor(path: String, index: Int): LearningDocument = when (path) {
        LearningDocument.UPPER.sourcePath -> LearningDocument.UPPER
        LearningDocument.LOWER.sourcePath -> LearningDocument.LOWER
        else -> {
            val fileName = path.substringAfterLast('/').dropLast(3)
            LearningDocument(
                id = path.dropLast(3),
                label = fileName.replace('_', ' ').ifBlank { "未命名题库" },
                sourcePath = path,
                sortOrder = 1000 + index,
            )
        }
    }

    private fun sortOrder(path: String): Int = when (path) {
        LearningDocument.UPPER.sourcePath -> LearningDocument.UPPER.sortOrder
        LearningDocument.LOWER.sourcePath -> LearningDocument.LOWER.sortOrder
        else -> 1000
    }

    companion object {
        private const val BACKGROUND_ROOT = "backgrounds/"
    }
}
