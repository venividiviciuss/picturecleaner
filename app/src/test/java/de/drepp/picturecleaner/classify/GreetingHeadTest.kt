package de.drepp.picturecleaner.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GreetingHeadTest {
    private val scorer = ClipScorer(
        mapOf(
            "photo" to listOf(floatArrayOf(1f, 0f)),
            "generated" to listOf(floatArrayOf(0f, 1f)),
            "document" to listOf(floatArrayOf(0.7f, 0.7f)),
        ),
        logitScale = 10f,
    )

    @Test
    fun packagedHeadLoads() {
        val head = GreetingHead.parse(File("src/main/assets/${GreetingHead.ASSET}").readText())
        val score = head.predict(FloatArray(GreetingHead.DIMENSIONS) { 1f })
        assertTrue(score in 0f..1f)
    }

    @Test
    fun rejectsTruncatedAsset() {
        assertThrows(IllegalArgumentException::class.java) { GreetingHead.parse("# head\n0.5\n1.0\n") }
    }

    @Test
    fun headReplacesZeroShotWhenPresent() {
        // Zero-shot would call this vector "generated"; the head knows better.
        val head = LogisticRegression.fromWeights(floatArrayOf(0f, -5f), 0f)
        val ranker = Ranker.build(scorer, includeDocuments = false, samples = emptyList(), pretrained = head)
        val embedding = floatArrayOf(0f, 1f)

        assertTrue(ranker.zeroShot(embedding) > 0.9f)
        assertTrue(ranker.score(embedding) < 0.1f)
    }

    @Test
    fun documentsCountOnlyWhenTheUserAsksForIt() {
        val head = LogisticRegression.fromWeights(floatArrayOf(-3f, -3f), 0f)
        val document = floatArrayOf(0.7f, 0.7f)

        assertTrue(Ranker.build(scorer, false, emptyList(), head).score(document) < 0.1f)
        assertTrue(Ranker.build(scorer, true, emptyList(), head).score(document) > 0.3f)
    }

    @Test
    fun userDecisionsNeverOutweighTheHead() {
        val head = LogisticRegression.fromWeights(floatArrayOf(1f, -1f), 0f)
        val samples = List(5000) { i ->
            val junk = i % 2 == 0
            TrainingSample(if (junk) floatArrayOf(1f, 0f) else floatArrayOf(0f, 1f), junk, isUserDecision = true)
        }
        assertEquals(0.5f, Ranker.build(scorer, false, samples, head).personalWeight, 1e-6f)
        assertEquals(100f / 500f, Ranker.build(scorer, false, samples.take(100), head).personalWeight, 1e-6f)
    }
}
