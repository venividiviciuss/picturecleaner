package de.drepp.picturecleaner.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.drepp.picturecleaner.R
import de.drepp.picturecleaner.classify.toBytes
import de.drepp.picturecleaner.data.AppDatabase
import de.drepp.picturecleaner.data.ImageEntry
import de.drepp.picturecleaner.data.ImageState
import de.drepp.picturecleaner.data.Label
import de.drepp.picturecleaner.files.SourceScope
import de.drepp.picturecleaner.files.Sources
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuarantineParityTest {
    @Test
    fun restoresAndLearnsDeferredDecisionsAndRemovesMissingEntries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.images()
        check(dao.all().isEmpty() && db.labels().all().isEmpty()) { "Test requires an empty app database" }
        check(Sources.listImages(SourceScope(includePrivate = true, includeSent = true)).isEmpty())
        check(Sources.listReferencePhotos().isEmpty())
        val files = mutableListOf<File>()
        val ids = mutableListOf<Long>()
        val originalPaths = mutableListOf<String>()
        var vm = MainViewModel(context.applicationContext as Application)
        fun temp(): File = File.createTempFile("parity-", ".png", context.cacheDir).also { files += it }
        fun absent(): File = temp().also { check(it.delete()) }
        suspend fun insert(original: File, current: File, state: ImageState): Long {
            originalPaths += original.path
            return dao.insert(ImageEntry(
                originalPath = original.path,
                currentPath = current.path,
                sizeBytes = 1,
                score = -1f,
                state = state,
            )).also { ids += it }
        }
        try {
            val invalid = temp().also { it.writeText("not an image") }
            val original = absent()
            val restoredId = insert(original, invalid, ImageState.QUARANTINED)
            db.labels().upsert(listOf(Label.userDecision(
                original.path, FloatArray(512) { if (it == 0) 1f else 0f }.toBytes(), junk = true,
            )))

            vm.trash(setOf(restoredId))
            waitUntilFinished(vm)
            assertTrue(invalid.exists())
            assertEquals(ImageState.QUARANTINED, checkNotNull(dao.findByPath(original.path)).state)

            vm.selected.value = setOf(restoredId)
            vm.restoreSelected()
            waitUntilFinished(vm)
            val restored = checkNotNull(dao.findByPath(original.path))
            assertEquals(ImageState.KEPT, restored.state)
            assertTrue(restored.pendingKeepDecision)
            assertTrue(original.exists())
            assertNull(restored.embedding)
            assertTrue(db.labels().all().none { it.originalPath == original.path })
            assertTrue(checkNotNull(vm.message.value).contains(context.getString(R.string.msg_restored_pending_learning, 1)))

            val external = temp().also(::writeImage)
            val externalMissing = absent()
            insert(external, externalMissing, ImageState.QUARANTINED)
            val missingOriginal = absent()
            val missingQuarantine = absent()
            insert(missingOriginal, missingQuarantine, ImageState.QUARANTINED)
            val oldKept = temp().also(::writeImage)
            insert(oldKept, oldKept, ImageState.KEPT)

            vm.syncQuarantine().join()
            assertNull(dao.findByPath(missingOriginal.path))
            assertTrue(checkNotNull(dao.findByPath(external.path)).pendingKeepDecision)
            assertFalse(checkNotNull(dao.findByPath(oldKept.path)).pendingKeepDecision)

            writeImage(original)
            vm.viewModelScope.cancel()
            vm = MainViewModel(context.applicationContext as Application)
            vm.scan()
            waitUntilFinished(vm)
            for (file in listOf(original, external)) {
                val entry = checkNotNull(dao.findByPath(file.path))
                assertEquals(ImageState.KEPT, entry.state)
                assertNotNull(entry.embedding)
                assertFalse(entry.pendingKeepDecision)
                assertTrue(db.labels().all().any { it.originalPath == file.path && !it.junk && !it.isReference })
            }
            assertTrue(db.labels().all().none { it.originalPath == oldKept.path })
        } finally {
            vm.viewModelScope.cancel()
            ids.forEach { dao.delete(it) }
            originalPaths.forEach { db.labels().delete(it) }
            files.forEach { it.delete() }
        }
    }

    private suspend fun waitUntilFinished(vm: MainViewModel) = withTimeout(300_000) {
        while (vm.progress.value != null) delay(100)
    }

    private fun writeImage(file: File) {
        val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.BLUE)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }
}
