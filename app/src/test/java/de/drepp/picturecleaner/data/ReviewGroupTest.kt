package de.drepp.picturecleaner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewGroupTest {
    @Test
    fun scoreDecidesUntilTheUserDoes() {
        assertEquals(ReviewGroup.DISCARD, reviewGroup(ImageState.SCORED, 0.9f, 0.9f))
        assertEquals(ReviewGroup.DOUBTFUL, reviewGroup(ImageState.SCORED, 0.89f, 0.9f))
        assertEquals(ReviewGroup.DOUBTFUL, reviewGroup(ImageState.SCORED, DOUBTFUL_FROM, 0.9f))
        assertEquals(ReviewGroup.KEEP, reviewGroup(ImageState.SCORED, 0.1f, 0.9f))
    }

    @Test
    fun userDecisionBeatsTheScore() {
        assertEquals(ReviewGroup.KEEP, reviewGroup(ImageState.KEPT, 1f, 0.9f))
        assertEquals(ReviewGroup.DISCARD, reviewGroup(ImageState.DISCARD, 0f, 0.9f))
        assertEquals(ReviewGroup.TRASH, reviewGroup(ImageState.TRASHED, 0f, 0.9f))
    }

    @Test
    fun unclassifiedFilesAreNotShown() {
        assertNull(reviewGroup(ImageState.SCORED, -1f, 0.9f))
        assertNull(reviewGroup(ImageState.SCORED, -2f, 0.9f))
    }

    @Test
    fun mostQuestionableFilesComeFirst() {
        val rows = listOf(0.95f, 0.99f, 0.91f, 0.3f, 0.6f, 0.01f, 0.15f).mapIndexed { i, score ->
            ImageRow(i.toLong(), "/a/$i.jpg", "/a/$i.jpg", 1, score, ImageState.SCORED)
        }
        val groups = ReviewGroups.of(rows, 0.9f)
        assertEquals(listOf(0.91f, 0.95f, 0.99f), groups.discard.map { it.score })
        assertEquals(listOf(0.6f, 0.3f), groups.doubtful.map { it.score })
        assertEquals(listOf(0.15f, 0.01f), groups.keep.map { it.score })
    }
}
