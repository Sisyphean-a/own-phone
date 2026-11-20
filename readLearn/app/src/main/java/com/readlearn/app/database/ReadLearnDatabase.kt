package com.readlearn.app.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.readlearn.app.content.AnswerOption
import com.readlearn.app.content.BackgroundLinker
import com.readlearn.app.content.ContentSnapshot
import com.readlearn.app.content.LearningBackground
import com.readlearn.app.content.LearningDocument
import com.readlearn.app.content.LearningQuestion
import com.readlearn.app.content.QuestionIdentity
import com.readlearn.app.progress.ProgressState

/**
 * Flow: source import, content queries and progress writes all share one SQLite transaction boundary.
 * Guarantee: Markdown is an import source only; the app reads questions and progress from this database.
 */
class ReadLearnDatabase private constructor(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE documents (
                id TEXT NOT NULL PRIMARY KEY,
                source_path TEXT NOT NULL UNIQUE,
                label TEXT NOT NULL,
                source_hash TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                imported_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE chapters (
                id TEXT NOT NULL PRIMARY KEY,
                document_id TEXT NOT NULL,
                name TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                FOREIGN KEY(document_id) REFERENCES documents(id) ON DELETE CASCADE,
                UNIQUE(document_id, name)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE questions (
                id TEXT NOT NULL PRIMARY KEY,
                source_key TEXT NOT NULL,
                document_id TEXT NOT NULL,
                chapter_id TEXT NOT NULL,
                title TEXT NOT NULL,
                prompt TEXT NOT NULL,
                answer_key TEXT,
                explanation TEXT NOT NULL,
                hint TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                FOREIGN KEY(document_id) REFERENCES documents(id) ON DELETE CASCADE,
                FOREIGN KEY(chapter_id) REFERENCES chapters(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE options (
                question_id TEXT NOT NULL,
                option_key TEXT NOT NULL,
                text TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                PRIMARY KEY(question_id, option_key),
                FOREIGN KEY(question_id) REFERENCES questions(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE question_progress (
                question_id TEXT NOT NULL PRIMARY KEY,
                completed INTEGER NOT NULL DEFAULT 0,
                wrong INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(question_id) REFERENCES questions(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE app_state (
                state_key TEXT NOT NULL PRIMARY KEY,
                state_value TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE backgrounds (
                id TEXT NOT NULL PRIMARY KEY,
                topic TEXT NOT NULL UNIQUE,
                body TEXT NOT NULL,
                source_label TEXT NOT NULL,
                source_url TEXT NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE question_backgrounds (
                question_id TEXT NOT NULL,
                background_id TEXT NOT NULL,
                PRIMARY KEY(question_id, background_id),
                FOREIGN KEY(question_id) REFERENCES questions(id) ON DELETE CASCADE,
                FOREIGN KEY(background_id) REFERENCES backgrounds(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX index_question_backgrounds_background_id ON question_backgrounds(background_id)")
        db.execSQL("CREATE INDEX index_chapters_document_id ON chapters(document_id)")
        db.execSQL("CREATE INDEX index_questions_document_id ON questions(document_id)")
        db.execSQL("CREATE INDEX index_questions_chapter_id ON questions(chapter_id)")
        db.execSQL("CREATE INDEX index_questions_source_key ON questions(document_id, source_key)")
        db.execSQL("CREATE INDEX index_options_question_id ON options(question_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion > newVersion) {
            throw IllegalStateException("Cannot downgrade database from version $oldVersion to $newVersion")
        }
        var version = oldVersion
        db.beginTransaction()
        try {
            if (version < 2) {
                db.execSQL("ALTER TABLE questions ADD COLUMN source_key TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE questions
                    SET source_key = document_id || '|' ||
                        COALESCE((SELECT name FROM chapters WHERE chapters.id = questions.chapter_id), '') || '|' ||
                        title || '|' || prompt
                    WHERE source_key = ''
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX index_questions_source_key ON questions(document_id, source_key)")
                version = 2
            }
            if (version < 3) {
                migrateQuestionProgressTable(db)
                version = 3
            }
            if (version < 4) {
                createBackgroundTables(db)
                version = 4
            }
            if (version != newVersion) {
                throw IllegalStateException("No migration is defined from database version $version to $newVersion")
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun migrateQuestionProgressTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE question_progress_new (
                question_id TEXT NOT NULL PRIMARY KEY,
                completed INTEGER NOT NULL DEFAULT 0,
                wrong INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(question_id) REFERENCES questions(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO question_progress_new(question_id, completed, wrong)
            SELECT question_id,
                   CASE WHEN attempted != 0 OR mastered != 0 THEN 1 ELSE 0 END,
                   wrong
            FROM question_progress
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE question_progress")
        db.execSQL("ALTER TABLE question_progress_new RENAME TO question_progress")
    }

    private fun createBackgroundTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS backgrounds (
                id TEXT NOT NULL PRIMARY KEY,
                topic TEXT NOT NULL UNIQUE,
                body TEXT NOT NULL,
                source_label TEXT NOT NULL,
                source_url TEXT NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS question_backgrounds (
                question_id TEXT NOT NULL,
                background_id TEXT NOT NULL,
                PRIMARY KEY(question_id, background_id),
                FOREIGN KEY(question_id) REFERENCES questions(id) ON DELETE CASCADE,
                FOREIGN KEY(background_id) REFERENCES backgrounds(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_question_backgrounds_background_id ON question_backgrounds(background_id)")
    }

    fun readBackgrounds(): List<LearningBackground> = readableDatabase.query(
        "backgrounds",
        arrayOf("id", "topic", "body", "source_label", "source_url"),
        null,
        null,
        null,
        null,
        "sort_order ASC, topic ASC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    LearningBackground(
                        id = cursor.getString(0),
                        topic = cursor.getString(1),
                        body = cursor.getString(2),
                        sourceLabel = cursor.getString(3),
                        sourceUrl = cursor.getString(4),
                    ),
                )
            }
        }
    }

    fun replaceBackgroundsInTransaction(backgrounds: List<LearningBackground>, links: Map<String, List<String>>) {
        backgrounds.forEachIndexed { index, background ->
            val values = ContentValues().apply {
                put("id", background.id)
                put("topic", background.topic)
                put("body", background.body)
                put("source_label", background.sourceLabel)
                put("source_url", background.sourceUrl)
                put("sort_order", index)
            }
            writableDatabase.insertWithOnConflict("backgrounds", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        val keepIds = backgrounds.mapTo(mutableSetOf(), LearningBackground::id)
        writableDatabase.query("backgrounds", arrayOf("id"), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                if (id !in keepIds) writableDatabase.delete("backgrounds", "id = ?", arrayOf(id))
            }
        }
        writableDatabase.delete("question_backgrounds", null, null)
        links.forEach { (questionId, backgroundIds) ->
            backgroundIds.forEach { backgroundId ->
                writableDatabase.insertWithOnConflict(
                    "question_backgrounds",
                    null,
                    ContentValues().apply {
                        put("question_id", questionId)
                        put("background_id", backgroundId)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
        }
    }

    fun readQuestionBackgroundIds(): Map<String, List<String>> {
        val links = linkedMapOf<String, LinkedHashSet<String>>()
        readableDatabase.query(
            "question_backgrounds",
            arrayOf("question_id", "background_id"),
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                links.getOrPut(cursor.getString(0)) { linkedSetOf() } += cursor.getString(1)
            }
        }
        return links.mapValues { (_, ids) -> ids.toList() }
    }

    inline fun <T> transaction(block: SQLiteDatabase.() -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val result = db.block()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    fun replaceDocument(document: LearningDocument, sourceHash: String, questions: List<LearningQuestion>): Boolean =
        transaction { replaceDocumentInTransaction(document, sourceHash, questions) }

    fun replaceDocumentInTransaction(
        document: LearningDocument,
        sourceHash: String,
        questions: List<LearningQuestion>,
    ): Boolean {
        if (!documentNeedsUpdate(document, sourceHash)) return false

        val oldQuestionIds = questionIds(document.id)
        val oldChapterIds = chapterIds(document.id)
        val existingQuestions = existingQuestions(document.id)
        val matchedIds = QuestionIdentity.matchExistingQuestionIds(questions, existingQuestions)
        val usedIds = oldQuestionIds.toMutableSet()
        val storedQuestions = questions.zip(matchedIds).map { (question, existingId) ->
            (existingId?.let { question.copy(id = it) }
                ?: question.copy(id = generatedQuestionId(document.id, question.sourceKey, usedIds)))
                .also { usedIds += it.id }
        }
        val newQuestionIds = storedQuestions.mapTo(mutableSetOf(), LearningQuestion::id)
        val chapters = storedQuestions
            .map { it.chapterId to it.chapter }
            .distinctBy { it.first }
        val newChapterIds = chapters.mapTo(mutableSetOf()) { it.first }

        upsertDocument(document, sourceHash)
        chapters.forEachIndexed { index, (chapterId, name) ->
            upsertChapter(chapterId, document.id, name, index)
        }
        storedQuestions.forEachIndexed { index, question ->
            upsertQuestion(question, index)
        }
        oldQuestionIds.filterNot(newQuestionIds::contains).forEach(::deleteQuestion)
        oldChapterIds.filterNot(newChapterIds::contains).forEach(::deleteChapter)
        return true
    }

    fun readContent(): ContentSnapshot = ContentSnapshot(
        documents = readDocuments(),
        questions = readQuestions(),
    )

    fun readQuestionIds(): Set<String> {
        val result = linkedSetOf<String>()
        readableDatabase.query("questions", arrayOf("id"), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) result += cursor.getString(0)
        }
        return result
    }

    fun readLegacyQuestionIdMapping(): Map<String, String> {
        val sourceHashes = readableDatabase.query(
            "documents",
            arrayOf("id", "source_hash"),
            "id IN (?, ?)",
            arrayOf(LearningDocument.UPPER.id, LearningDocument.LOWER.id),
            null,
            null,
            null,
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
            }
        }
        val mapping = linkedMapOf<String, String>()
        readableDatabase.query(
            "questions",
            arrayOf("document_id", "sort_order", "id"),
            "document_id IN (?, ?)",
            arrayOf(LearningDocument.UPPER.id, LearningDocument.LOWER.id),
            null,
            null,
            "document_id ASC, sort_order ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(0)
                val legacyId = "$documentId-${(cursor.getInt(1) + 1).toString().padStart(3, '0')}"
                val currentId = cursor.getString(2)
                if (isLegacyQuestionOrderCompatible(documentId, sourceHashes[documentId])) {
                    mapping[legacyId] = currentId
                }
            }
        }
        return mapping
    }

    fun readProgressState(): ProgressState {
        val completed = linkedSetOf<String>()
        val wrong = linkedSetOf<String>()
        readableDatabase.query(
            "question_progress",
            arrayOf("question_id", "completed", "wrong"),
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val questionId = cursor.getString(0)
                if (cursor.getInt(1) != 0) completed += questionId
                if (cursor.getInt(2) != 0) wrong += questionId
            }
        }
        return ProgressState(
            completedIds = completed,
            wrongIds = wrong,
            lastQuestionId = readAppState(LAST_QUESTION_KEY),
        )
    }

    fun writeProgressState(db: SQLiteDatabase, state: ProgressState) {
        db.delete("question_progress", null, null)
        val ids = state.completedIds + state.wrongIds
        ids.forEach { questionId -> writeQuestionProgress(db, questionId, state) }
        writeLastQuestion(db, state.lastQuestionId)
    }

    fun writeQuestionProgress(db: SQLiteDatabase, questionId: String, state: ProgressState) {
        val completed = questionId in state.completedIds
        val wrong = questionId in state.wrongIds
        if (!completed && !wrong) {
            db.delete("question_progress", "question_id = ?", arrayOf(questionId))
            return
        }
        db.insertWithOnConflict(
            "question_progress",
            null,
            ContentValues().apply {
                put("question_id", questionId)
                put("completed", if (completed) 1 else 0)
                put("wrong", if (wrong) 1 else 0)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun writeLastQuestion(db: SQLiteDatabase, questionId: String?) {
        if (questionId == null) {
            db.delete("app_state", "state_key = ?", arrayOf(LAST_QUESTION_KEY))
        } else {
            writeAppState(db, LAST_QUESTION_KEY, questionId)
        }
    }

    fun clearProgress(db: SQLiteDatabase) {
        db.delete("question_progress", null, null)
        writeLastQuestion(db, null)
    }

    fun readAppState(key: String): String? = readableDatabase.query(
        "app_state",
        arrayOf("state_value"),
        "state_key = ?",
        arrayOf(key),
        null,
        null,
        null,
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun writeAppState(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "app_state",
            null,
            ContentValues().apply {
                put("state_key", key)
                put("state_value", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun documentNeedsUpdate(document: LearningDocument, sourceHash: String): Boolean = readableDatabase.query(
        "documents",
        arrayOf("source_hash", "source_path", "label", "sort_order"),
        "id = ?",
        arrayOf(document.id),
        null,
        null,
        null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use true
        cursor.getString(0) != sourceHash ||
            cursor.getString(1) != document.sourcePath ||
            cursor.getString(2) != document.label ||
            cursor.getInt(3) != document.sortOrder
    }

    private fun upsertDocument(document: LearningDocument, sourceHash: String) {
        val values = ContentValues().apply {
            put("id", document.id)
            put("source_path", document.sourcePath)
            put("label", document.label)
            put("source_hash", sourceHash)
            put("sort_order", document.sortOrder)
            put("imported_at", System.currentTimeMillis())
        }
        val db = writableDatabase
        db.insertWithOnConflict("documents", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        db.update("documents", values, "id = ?", arrayOf(document.id))
    }

    private fun chapterIds(documentId: String): List<String> = readableDatabase.query(
        "chapters",
        arrayOf("id"),
        "document_id = ?",
        arrayOf(documentId),
        null,
        null,
        null,
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private fun questionIds(documentId: String): List<String> = readableDatabase.query(
        "questions",
        arrayOf("id"),
        "document_id = ?",
        arrayOf(documentId),
        null,
        null,
        "sort_order ASC",
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private fun existingQuestions(documentId: String): List<QuestionIdentity.ExistingQuestion> = readableDatabase.rawQuery(
        """
        SELECT q.id, q.source_key, c.name, q.title
        FROM questions q
        JOIN chapters c ON c.id = q.chapter_id
        WHERE q.document_id = ?
        ORDER BY q.sort_order ASC
        """.trimIndent(),
        arrayOf(documentId),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    QuestionIdentity.ExistingQuestion(
                        id = cursor.getString(0),
                        sourceKey = cursor.getString(1),
                        chapter = cursor.getString(2),
                        title = cursor.getString(3),
                    ),
                )
            }
        }
    }

    private fun generatedQuestionId(documentId: String, sourceKey: String, usedIds: Set<String>): String {
        val digest = java.security.MessageDigest
            .getInstance("SHA-256")
            .digest(sourceKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        val base = "$documentId-new-${digest.take(12)}"
        var candidate = base
        var suffix = 2
        while (candidate in usedIds) {
            candidate = "$base-$suffix"
            suffix += 1
        }
        return candidate
    }

    private fun upsertChapter(id: String, documentId: String, name: String, sortOrder: Int) {
        val values = ContentValues().apply {
            put("id", id)
            put("document_id", documentId)
            put("name", name)
            put("sort_order", sortOrder)
        }
        val db = writableDatabase
        db.insertWithOnConflict("chapters", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        db.update("chapters", values, "id = ?", arrayOf(id))
    }

    private fun upsertQuestion(question: LearningQuestion, sortOrder: Int) {
        val values = ContentValues().apply {
            put("id", question.id)
            put("source_key", question.sourceKey)
            put("document_id", question.documentId)
            put("chapter_id", question.chapterId)
            put("title", question.title)
            put("prompt", question.prompt)
            question.answerKey?.let { put("answer_key", it) } ?: putNull("answer_key")
            put("explanation", question.explanation)
            put("hint", question.hint)
            put("sort_order", sortOrder)
        }
        val db = writableDatabase
        db.insertWithOnConflict("questions", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        db.update("questions", values, "id = ?", arrayOf(question.id))
        db.delete("options", "question_id = ?", arrayOf(question.id))
        question.options.forEachIndexed { optionOrder, option ->
            db.insertOrThrow(
                "options",
                null,
                ContentValues().apply {
                    put("question_id", question.id)
                    put("option_key", option.key)
                    put("text", option.text)
                    put("sort_order", optionOrder)
                },
            )
        }
    }

    private fun deleteQuestion(id: String) {
        writableDatabase.delete("questions", "id = ?", arrayOf(id))
    }

    private fun deleteChapter(id: String) {
        writableDatabase.delete("chapters", "id = ?", arrayOf(id))
    }

    private fun readDocuments(): List<LearningDocument> = readableDatabase.query(
        "documents",
        arrayOf("id", "label", "source_path", "sort_order"),
        null,
        null,
        null,
        null,
        "sort_order ASC, id ASC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    LearningDocument(
                        id = cursor.getString(0),
                        label = cursor.getString(1),
                        sourcePath = cursor.getString(2),
                        sortOrder = cursor.getInt(3),
                    ),
                )
            }
        }
    }

    private fun readQuestions(): List<LearningQuestion> {
        data class Builder(
            val id: String,
            val sourceKey: String,
            val documentId: String,
            val chapter: String,
            val chapterId: String,
            val title: String,
            val prompt: String,
            val answerKey: String?,
            val explanation: String,
            val hint: String,
            val options: MutableList<AnswerOption> = mutableListOf(),
        )

        val builders = linkedMapOf<String, Builder>()
        readableDatabase.rawQuery(
            """
            SELECT q.id, q.source_key, q.document_id, c.name, q.chapter_id, q.title, q.prompt,
                   q.answer_key, q.explanation, q.hint, o.option_key, o.text
            FROM questions q
            JOIN chapters c ON c.id = q.chapter_id
            LEFT JOIN options o ON o.question_id = q.id
            JOIN documents d ON d.id = q.document_id
            ORDER BY d.sort_order ASC, c.sort_order ASC, q.sort_order ASC, o.sort_order ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val builder = builders.getOrPut(id) {
                    Builder(
                        id = id,
                        sourceKey = cursor.getString(1),
                        documentId = cursor.getString(2),
                        chapter = cursor.getString(3),
                        chapterId = cursor.getString(4),
                        title = cursor.getString(5),
                        prompt = cursor.getString(6),
                        answerKey = cursor.getStringOrNull(7),
                        explanation = cursor.getString(8),
                        hint = cursor.getString(9),
                    )
                }
                if (!cursor.isNull(10)) {
                    builder.options += AnswerOption(cursor.getString(10), cursor.getString(11))
                }
            }
        }
        return builders.values.map { builder ->
            LearningQuestion(
                id = builder.id,
                sourceKey = builder.sourceKey,
                documentId = builder.documentId,
                chapter = builder.chapter,
                chapterId = builder.chapterId,
                title = builder.title,
                prompt = builder.prompt,
                options = builder.options.toList(),
                answerKey = builder.answerKey,
                explanation = builder.explanation,
                hint = builder.hint,
            )
        }
    }

    private fun android.database.Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    companion object {
        private const val DATABASE_NAME = "readlearn.db"
        private const val DATABASE_VERSION = 4
        private const val LAST_QUESTION_KEY = "last_question_id"
        private val LEGACY_ORDER_COMPATIBLE_SOURCE_HASHES = mapOf(
            LearningDocument.UPPER.id to setOf(
                "be2778ec6fcd6061bbf66e4698881a38381299626fec3cdb5e870fd401f4bbb4",
                "4b471e91615b23ea2f7dd0bfa73ec07e63444c5c312bcf686f02f81a5e52677b",
                "60bf0147e9cec24a32b7bb5598c66c65f1046647857074680c277fb9d9c4c636",
            ),
            LearningDocument.LOWER.id to setOf(
                "8a25da0dae4a5045f1a561976e888de8e96b2b4baf849a80b718a2014ac30470",
                "8ae90e7575cc8888130601c69450fff6a3d61b45a7dc8b142ee5389360c3895c",
                "b6180ba2f87e131880589246d6dd658f529362e556b8bb7a1785709bc8fe50fd",
            ),
        )
        const val LEGACY_PROGRESS_MIGRATED_KEY = "legacy_progress_migrated"
        const val LEGACY_PROGRESS_RECOVERED_KEY = "legacy_progress_recovered"

        internal fun isLegacyQuestionOrderCompatible(documentId: String, sourceHash: String?): Boolean =
            sourceHash != null && sourceHash in LEGACY_ORDER_COMPATIBLE_SOURCE_HASHES[documentId].orEmpty()

        @Volatile
        private var instance: ReadLearnDatabase? = null

        fun getInstance(context: Context): ReadLearnDatabase =
            instance ?: synchronized(this) {
                instance ?: ReadLearnDatabase(context).also { instance = it }
            }
    }
}
