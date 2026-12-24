package de.drepp.picturecleaner.classify

/**
 * Итоговый балл «мусорности». Старт — zero-shot CLIP; по мере накопления
 * решений пользователя вес переходит к персональной модели, но zero-shot
 * не исчезает совсем — он держит то, о чём решений ещё не было.
 */
class Ranker(
    private val scorer: ClipScorer,
    private val includeDocuments: Boolean,
    private val personal: LogisticRegression?,
    decisionCount: Int,
    private val pretrained: LogisticRegression? = null,
) {
    /**
     * With the pretrained head the personal model may only refine the result: it
     * sees far fewer documents and photos, so it never gets more than half the vote.
     */
    val personalWeight: Float = when {
        personal == null -> 0f
        pretrained == null -> decisionCount / (decisionCount + PRIOR_STRENGTH)
        else -> (decisionCount / (decisionCount + PRETRAINED_STRENGTH)).coerceAtMost(MAX_PERSONAL_WEIGHT)
    }

    fun zeroShot(embedding: FloatArray): Float {
        val p = scorer.score(embedding)
        return (p["generated"] ?: 0f) + if (includeDocuments) p["document"] ?: 0f else 0f
    }

    /** Score before any user decision: pretrained head if available, zero-shot otherwise. */
    fun prior(embedding: FloatArray): Float {
        val head = pretrained ?: return zeroShot(embedding)
        val greeting = head.predict(embedding)
        if (!includeDocuments) return greeting
        return (greeting + (scorer.score(embedding)["document"] ?: 0f)).coerceAtMost(1f)
    }

    fun score(embedding: FloatArray): Float {
        val prior = prior(embedding)
        val model = personal ?: return prior
        return personalWeight * model.predict(embedding) + (1 - personalWeight) * prior
    }

    companion object {
        const val MIN_PER_CLASS = 10
        private const val PRIOR_STRENGTH = 100f
        private const val PRETRAINED_STRENGTH = 400f
        private const val MAX_PERSONAL_WEIGHT = 0.5f

        fun build(
            scorer: ClipScorer,
            includeDocuments: Boolean,
            samples: List<TrainingSample>,
            pretrained: LogisticRegression? = null,
        ): Ranker {
            val userJunk = samples.count { it.isUserDecision && it.junk }
            val userKeep = samples.count { it.isUserDecision && !it.junk }
            val decisionCount = userJunk + userKeep
            val trainable = userJunk >= MIN_PER_CLASS && userKeep >= MIN_PER_CLASS
            val model = if (trainable) {
                LogisticRegression.train(samples.map { it.embedding }, samples.map { it.junk })
            } else {
                null
            }
            return Ranker(scorer, includeDocuments, model, decisionCount, pretrained)
        }
    }
}

data class TrainingSample(
    val embedding: FloatArray,
    val junk: Boolean,
    val isUserDecision: Boolean,
)
