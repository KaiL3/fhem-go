package io.github.kail3.fhemgo.core.fhem

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** FHEM's timestamp format `YYYY-MM-DD HH:MM:SS` in the server's local time (`TimeNow`). */
internal object FhemTime {

    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** Null for missing or malformed text. */
    fun parse(text: String?): LocalDateTime? {
        if (text.isNullOrEmpty()) return null
        return try {
            LocalDateTime.parse(text, format)
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
