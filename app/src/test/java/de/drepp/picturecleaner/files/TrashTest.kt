package de.drepp.picturecleaner.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class TrashTest {
    private val today: LocalDate = LocalDate.of(2027, 1, 31)

    @Test
    fun keepsFilesForThirtyFullDays() {
        assertFalse(Trash.isExpired("2027-01-31", today))
        assertFalse(Trash.isExpired("2027-01-01", today))
        assertTrue(Trash.isExpired("2026-12-31", today))
    }

    @Test
    fun neverExpiresFoldersItDidNotCreate() {
        for (name in listOf("", "Camera", "2026", "2026-13-40", "old 2020-01-01", ".nomedia")) {
            assertNull(Trash.dayOf(name))
            assertFalse(Trash.isExpired(name, today))
        }
    }

    @Test
    fun listsOnlyExpiredDayFolders() {
        val dir = Files.createTempDirectory("picturecleaner-trash-test").toFile()
        try {
            for (name in listOf("2026-11-02", "2027-01-20", "Camera")) File(dir, name).mkdir()
            File(dir, "2020-01-01").writeText("a file, not a folder")
            assertEquals(listOf("2026-11-02"), Trash.expiredFolders(dir, today).map { it.name })
            assertEquals(emptyList<File>(), Trash.expiredFolders(File(dir, "missing"), today))
        } finally {
            dir.deleteRecursively()
        }
    }
}
