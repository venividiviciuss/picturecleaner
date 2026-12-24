package de.drepp.picturecleaner.classify

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.util.Log
import de.drepp.picturecleaner.files.Sources
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.FloatBuffer
import kotlin.math.sqrt

class ClipClassifier(context: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val model = context.assets.open("clip_visual.onnx").use { it.readBytes() }
        session = env.createSession(model, OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) })
    }

    /** Эмбеддинг CLIP; null, если файл не декодируется. Для видео — среднее по трём кадрам. */
    fun embed(file: File): FloatArray? {
        if (!Sources.isVideo(file.path)) return decode(file)?.let(::embedBitmap)
        val frames = videoFrames(file).map { frame -> embedBitmap(resize(frame)) }
        if (frames.isEmpty()) return null
        val mean = FloatArray(frames[0].size)
        for (f in frames) {
            val norm = sqrt(f.fold(0f) { acc, v -> acc + v * v }).coerceAtLeast(1e-6f)
            for (i in mean.indices) mean[i] += f[i] / norm / frames.size
        }
        return mean
    }

    private fun videoFrames(file: File): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
            listOf(0.1, 0.5, 0.9).mapNotNull { at ->
                retriever.getScaledFrameAtTime((durationUs * at).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, SIZE * 2, SIZE * 2)
            }
        } catch (e: Exception) {
            Log.w("PictureCleaner", "Could not read video frames", e)
            emptyList()
        } finally {
            retriever.release()
        }
    }

    private fun embedBitmap(bitmap: Bitmap): FloatArray {
        val input = toChw(bitmap)
        bitmap.recycle()
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { tensor ->
            session.run(mapOf("image" to tensor)).use { result ->
                @Suppress("UNCHECKED_CAST")
                (result[0].value as Array<FloatArray>)[0]
            }
        }
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val orientation = try {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: IOException) {
            Log.w("PictureCleaner", "Could not read image orientation", e)
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        val oriented = if (matrix.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (oriented !== raw) raw.recycle()
        return resize(oriented)
    }

    private fun resize(raw: Bitmap): Bitmap {
        val scaled = Bitmap.createScaledBitmap(raw, SIZE, SIZE, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun toChw(bitmap: Bitmap): FloatArray {
        val pixels = IntArray(SIZE * SIZE)
        bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        val plane = SIZE * SIZE
        val out = FloatArray(3 * plane)
        for (i in pixels.indices) {
            val p = pixels[i]
            out[i] = ((p shr 16) and 0xFF) / 127.5f - 1f
            out[plane + i] = ((p shr 8) and 0xFF) / 127.5f - 1f
            out[2 * plane + i] = (p and 0xFF) / 127.5f - 1f
        }
        return out
    }

    override fun close() {
        session.close()
    }

    companion object {
        const val SIZE = 384

        fun loadGreetingHead(context: Context): LogisticRegression =
            GreetingHead.parse(context.assets.open(GreetingHead.ASSET).bufferedReader().use { it.readText() })

        fun loadScorer(context: Context): ClipScorer {
            val json = JSONObject(context.assets.open("clip_text.json").bufferedReader().use { it.readText() })
            val groupsJson = json.getJSONObject("groups")
            val groups = groupsJson.keys().asSequence().associateWith { name ->
                val rows = groupsJson.getJSONArray(name)
                List(rows.length()) { i ->
                    val row = rows.getJSONArray(i)
                    FloatArray(row.length()) { j -> row.getDouble(j).toFloat() }
                }
            }
            return ClipScorer(groups, json.getDouble("logitScale").toFloat())
        }
    }
}
