package de.drepp.picturecleaner.classify

import android.content.Context
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.Label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal fun List<Label>.toTrainingSamples(): List<TrainingSample> =
    map { TrainingSample(it.embedding.toFloats(), it.junk, isUserDecision = !it.isReference) }

/**
 * Обучение и пересчёт баллов, общие для главного экрана и «Поделиться».
 * Одна на процесс: пересчёт под замком, чтобы два источника не писали
 * баллы наперегонки.
 */
class Scoring private constructor(context: Context) {
    private val db = AppDatabase.get(context)
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val scorer by lazy { ClipClassifier.loadScorer(context) }
    private val pretrained by lazy { ClipClassifier.loadGreetingHead(context) }
    private val lock = Mutex()

    val personalWeight = MutableStateFlow(0f)

    var includeDocuments: Boolean
        get() = prefs.getBoolean(KEY_DOCUMENTS, false)
        set(value) = prefs.edit().putBoolean(KEY_DOCUMENTS, value).apply()

    suspend fun buildRanker(): Ranker = withContext(Dispatchers.Default) {
        val all = db.labels().all()
        Ranker.build(
            scorer,
            includeDocuments,
            all.toTrainingSamples(),
            pretrained,
        )
            .also { personalWeight.value = it.personalWeight }
    }

    /** Переобучает персональную модель и пересчитывает баллы по сохранённым эмбеддингам. */
    suspend fun <T> exclusive(block: suspend () -> T): T = lock.withLock { block() }

    suspend fun rescoreAll() = exclusive { rescoreAllLocked() }

    suspend fun rescoreAllLocked() {
        val ranker = buildRanker()
        val dao = db.images()
        var afterId = 0L
        while (true) {
            val rows = dao.withEmbedding(afterId, BATCH)
            if (rows.isEmpty()) break
            val updated = withContext(Dispatchers.Default) {
                rows.mapNotNull { entry ->
                    val score = ranker.score(entry.embedding!!.toFloats())
                    if (score != entry.score) entry.copy(score = score) else null
                }
            }
            dao.updateAll(updated)
            afterId = rows.last().id
        }
    }

    companion object {
        private const val BATCH = 128
        private const val KEY_DOCUMENTS = "includeDocuments"

        @Volatile private var instance: Scoring? = null

        fun get(context: Context): Scoring = instance ?: synchronized(this) {
            instance ?: Scoring(context.applicationContext).also { instance = it }
        }
    }
}
