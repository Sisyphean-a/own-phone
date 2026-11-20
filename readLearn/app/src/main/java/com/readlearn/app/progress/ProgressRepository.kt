package com.readlearn.app.progress

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.readlearn.app.database.ReadLearnDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.legacyReadLearnDataStore by preferencesDataStore(name = "readlearn_progress")

/**
 * Flow: migrate the old DataStore snapshot once, then keep all progress and resume state in SQLite.
 * Guarantee: every write is serialized and committed together with the database snapshot it exposes.
 */
class ProgressRepository(context: Context) {
    private val database = ReadLearnDatabase.getInstance(context)
    private val legacyDataStore = context.applicationContext.legacyReadLearnDataStore
    private val writeMutex = Mutex()
    private val _state = MutableStateFlow(ProgressState())
    val state: StateFlow<ProgressState> = _state.asStateFlow()

    suspend fun initialize(validQuestionIds: Set<String>) = withContext(Dispatchers.IO) {
        val legacy = legacyDataStore.data.first()
            .toProgressState()
            .remapLegacyIds(database.readLegacyQuestionIdMapping())
        writeMutex.withLock {
            database.transaction {
                val migrationNeeded = database.readAppState(ReadLearnDatabase.LEGACY_PROGRESS_MIGRATED_KEY) == null
                val recoveryNeeded = database.readAppState(ReadLearnDatabase.LEGACY_PROGRESS_RECOVERED_KEY) == null
                if (migrationNeeded || recoveryNeeded) {
                    val restored = database.readProgressState()
                        .restoreMissingFrom(legacy)
                        .intersect(validQuestionIds)
                    database.writeProgressState(this, restored)
                    if (migrationNeeded) {
                        database.writeAppState(this, ReadLearnDatabase.LEGACY_PROGRESS_MIGRATED_KEY, "1")
                    }
                    if (recoveryNeeded) {
                        database.writeAppState(this, ReadLearnDatabase.LEGACY_PROGRESS_RECOVERED_KEY, "1")
                    }
                }
            }
            _state.value = database.readProgressState().intersect(validQuestionIds)
        }
    }

    suspend fun recordAnswer(questionId: String, correct: Boolean) {
        update(questionId) { it.afterAnswer(questionId, correct).copy(lastQuestionId = questionId) }
    }

    suspend fun markRead(questionId: String) {
        update(questionId) { it.afterRead(questionId).copy(lastQuestionId = questionId) }
    }

    suspend fun setLastQuestion(questionId: String) {
        update(null) { it.copy(lastQuestionId = questionId) }
    }

    suspend fun clearProgress() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            database.transaction {
                database.clearProgress(this)
            }
            _state.value = ProgressState()
        }
    }

    private suspend fun update(
        questionId: String?,
        transform: (ProgressState) -> ProgressState,
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val next = database.transaction {
                val nextState = transform(database.readProgressState())
                questionId?.let { database.writeQuestionProgress(this, it, nextState) }
                database.writeLastQuestion(this, nextState.lastQuestionId)
                nextState
            }
            _state.value = next
        }
    }

    private fun ProgressState.remapLegacyIds(mapping: Map<String, String>): ProgressState = copy(
        completedIds = completedIds.mapTo(linkedSetOf()) { mapping[it] ?: it },
        wrongIds = wrongIds.mapTo(linkedSetOf()) { mapping[it] ?: it },
        lastQuestionId = lastQuestionId?.let { mapping[it] ?: it },
    )

    private fun Preferences.toProgressState(): ProgressState = ProgressState(
        completedIds = this[LegacyKeys.completed].orEmpty() + this[LegacyKeys.legacyCompleted].orEmpty(),
        wrongIds = this[LegacyKeys.wrong].orEmpty(),
        lastQuestionId = this[LegacyKeys.lastQuestion],
    )

    private object LegacyKeys {
        // Keep both old keys as one completed set; no mastery state is restored separately.
        val completed = stringSetPreferencesKey("attempted_ids")
        val legacyCompleted = stringSetPreferencesKey("mastered_ids")
        val wrong = stringSetPreferencesKey("wrong_ids")
        val lastQuestion = stringPreferencesKey("last_question_id")
    }
}
