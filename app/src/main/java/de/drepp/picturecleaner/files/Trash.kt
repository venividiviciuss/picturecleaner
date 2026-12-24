package de.drepp.picturecleaner.files

import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Rules of the 30-day trash. Every deleted file goes to a subfolder named after
 * the day of deletion (yyyy-MM-dd), so its age is known even without the database.
 */
object Trash {
    const val KEEP_DAYS = 30L

    fun folderName(day: LocalDate): String = day.toString()

    /** Day encoded in a trash subfolder name; null for anything the app did not create. */
    fun dayOf(folderName: String): LocalDate? = try {
        LocalDate.parse(folderName)
    } catch (_: DateTimeParseException) {
        null
    }

    fun isExpired(folderName: String, today: LocalDate): Boolean {
        val day = dayOf(folderName) ?: return false
        return day.plusDays(KEEP_DAYS).isBefore(today)
    }

    fun expiredFolders(trashDir: File, today: LocalDate): List<File> =
        trashDir.listFiles().orEmpty().filter { it.isDirectory && isExpired(it.name, today) }
}
