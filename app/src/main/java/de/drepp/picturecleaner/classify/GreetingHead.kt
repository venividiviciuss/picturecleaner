package de.drepp.picturecleaner.classify

/**
 * Pretrained linear head on top of the PE-Core-T embedding: probability that an
 * image is a forwarded greeting card rather than a photo, a document or a chat
 * screenshot. The asset is a plain list of numbers: the bias, then one weight
 * per embedding dimension. Lines starting with '#' are comments.
 */
object GreetingHead {
    const val ASSET = "greeting_head.txt"
    const val DIMENSIONS = 512

    fun parse(text: String): LogisticRegression {
        val values = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.toFloat() }
            .toList()
        require(values.size == DIMENSIONS + 1) { "Unexpected head size: ${values.size}" }
        return LogisticRegression.fromWeights(values.drop(1).toFloatArray(), values[0])
    }
}
