package de.drepp.picturecleaner.data

/** Where a checked file is shown for review. Files are not moved until the user confirms. */
enum class ReviewGroup { DISCARD, DOUBTFUL, KEEP, TRASH }

/** What the review grids need; the embedding is left out because the lists can be long. */
data class ImageRow(
    val id: Long,
    val originalPath: String,
    val currentPath: String,
    val sizeBytes: Long,
    val score: Float,
    val state: ImageState,
)

/** Scores from here up to the user's threshold are doubtful. */
const val DOUBTFUL_FROM = 0.2f

/** The user's decision always wins; without one the score decides. Null: not classified yet. */
fun reviewGroup(state: ImageState, score: Float, threshold: Float): ReviewGroup? = when (state) {
    ImageState.TRASHED -> ReviewGroup.TRASH
    ImageState.QUARANTINED, ImageState.DISCARD -> ReviewGroup.DISCARD
    ImageState.KEPT -> ReviewGroup.KEEP
    ImageState.SCORED -> when {
        score < 0f -> null
        score >= threshold -> ReviewGroup.DISCARD
        score >= DOUBTFUL_FROM -> ReviewGroup.DOUBTFUL
        else -> ReviewGroup.KEEP
    }
}

data class ReviewGroups(
    val discard: List<ImageRow> = emptyList(),
    val doubtful: List<ImageRow> = emptyList(),
    val keep: List<ImageRow> = emptyList(),
    val trash: List<ImageRow> = emptyList(),
) {
    companion object {
        /** In every group the files most likely to be in the wrong place come first. */
        fun of(rows: List<ImageRow>, threshold: Float): ReviewGroups {
            val groups = rows.groupBy { reviewGroup(it.state, it.score, threshold) }
            return ReviewGroups(
                discard = groups[ReviewGroup.DISCARD].orEmpty().sortedBy { it.score },
                doubtful = groups[ReviewGroup.DOUBTFUL].orEmpty().sortedByDescending { it.score },
                keep = groups[ReviewGroup.KEEP].orEmpty().sortedByDescending { it.score },
                trash = groups[ReviewGroup.TRASH].orEmpty().sortedByDescending { it.currentPath },
            )
        }
    }
}
