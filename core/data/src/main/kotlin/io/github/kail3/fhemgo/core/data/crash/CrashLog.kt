package io.github.kail3.fhemgo.core.data.crash

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.kail3.fhemgo.core.data.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** A crash written by [CrashLog]: when it happened and the report as plain text. */
data class CrashReport(val time: Instant, val text: String)

/**
 * Local crash log (docs/04-security.md, 4.7): an uncaught exception is
 * written to a text file in the app's folder that is not backed up, before
 * Android ends the app. Nothing leaves the device unless the user shares a
 * report. User info in URLs, CSRF tokens, commands and `Authorization`
 * values are removed before a report is written; only the newest
 * [MAX_REPORTS] reports are kept.
 */
@Singleton
class CrashLog internal constructor(
    private val directory: File,
    private val describeApp: () -> String,
    private val now: () -> Instant,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ) : this(
        directory = File(context.noBackupFilesDir, DIRECTORY),
        describeApp = { describe(context) },
        now = Instant::now,
        dispatcher = dispatcher,
    )

    /**
     * Writes a report for every uncaught exception and then hands it on to
     * the handler set before, which ends the app as usual.
     */
    fun install() {
        val app = describeApp()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // The report must never stand in the way of the regular crash handling.
            try {
                write(app, thread, error)
            } catch (_: Throwable) {
                // The app ends anyway, just without a report.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The kept reports, newest first. */
    suspend fun reports(): List<CrashReport> = withContext(dispatcher) {
        reportFiles().map { (time, file) -> CrashReport(time, file.readText()) }
    }

    /** Deletes all reports. */
    suspend fun clear() {
        withContext(dispatcher) { reportFiles().forEach { (_, file) -> file.delete() } }
    }

    internal fun write(app: String, thread: Thread, error: Throwable) {
        val time = now()
        val report = buildString {
            appendLine(app)
            appendLine("Time: $time")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(error.stackTraceToString())
        }
        directory.mkdirs()
        File(directory, "$PREFIX${time.toEpochMilli()}$SUFFIX").writeText(shorten(redact(report)))
        reportFiles().drop(MAX_REPORTS).forEach { (_, file) -> file.delete() }
    }

    private fun reportFiles(): List<Pair<Instant, File>> =
        directory.listFiles().orEmpty()
            .mapNotNull { file ->
                file.name.removeSurrounding(PREFIX, SUFFIX).toLongOrNull()?.let { Instant.ofEpochMilli(it) to file }
            }
            .sortedByDescending { it.first }

    internal companion object {
        const val MAX_REPORTS = 5

        /** Keeps a shared report well below what Android passes between apps, even with [MAX_REPORTS] reports. */
        const val MAX_LENGTH = 16 * 1024

        private const val DIRECTORY = "crash-reports"
        private const val PREFIX = "crash-"
        private const val SUFFIX = ".txt"
        private const val TRUNCATED = "\n[truncated]"

        private val SECRETS = listOf(
            // User and password in front of the host of a URL.
            Regex("""(\b[a-z][a-z0-9+.-]*://)[^/\s@]+(?=@)""", RegexOption.IGNORE_CASE),
            // CSRF token and commands in URLs, forms and FHEMWEB's page.
            Regex("""(\b(?:fwcsrf|cmd(?:\.[\w.-]+)?)=['"]?)[^&\s'"]+""", RegexOption.IGNORE_CASE),
            // The value of an Authorization header.
            Regex("""(\bauthorization:\s*(?:basic\s+|bearer\s+)?)[^\s,;]+""", RegexOption.IGNORE_CASE),
        )

        fun redact(text: String): String = SECRETS.fold(text) { result, secret -> result.replace(secret, "$1***") }

        fun shorten(text: String): String =
            if (text.length <= MAX_LENGTH) text else text.take(MAX_LENGTH - TRUNCATED.length) + TRUNCATED

        private fun describe(context: Context): String {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val name = context.applicationInfo.loadLabel(context.packageManager)
            return "$name ${info.versionName} (${info.longVersionCode})\n" +
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"
        }
    }
}
