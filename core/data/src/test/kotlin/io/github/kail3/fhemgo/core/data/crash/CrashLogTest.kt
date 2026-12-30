package io.github.kail3.fhemgo.core.data.crash

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

class CrashLogTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var time = Instant.parse("2026-12-18T09:30:00Z")
    private val directory: File by lazy { File(folder.root, "crash-reports") }
    private val log by lazy { CrashLog(directory, describeApp = { APP }, now = { time }, dispatcher = Dispatchers.Unconfined) }

    @Test
    fun `writes the app, the time, the thread and the stack trace`() = runBlocking<Unit> {
        val error = IllegalStateException("tile without a device", IllegalArgumentException("empty name"))

        log.write(APP, Thread("worker"), error)

        val report = log.reports().single()
        assertEquals(time, report.time)
        assertTrue(report.text.startsWith("$APP\nTime: 2026-12-18T09:30:00Z\nThread: worker\n\n"))
        assertTrue("java.lang.IllegalStateException: tile without a device" in report.text)
        assertTrue("Caused by: java.lang.IllegalArgumentException: empty name" in report.text)
        assertTrue("at io.github.kail3.fhemgo.core.data.crash.CrashLogTest" in report.text)
    }

    @Test
    fun `removes user info in URLs, CSRF tokens, commands and Authorization values`() = runBlocking<Unit> {
        val error = IllegalStateException(
            "POST https://user:secret@fhem.example:8083/fhem?XHR=1&cmd=set%20lamp%20on&fwcsrf=csrf_123 failed, " +
                "page fwcsrf='csrf_456', form cmd.lamp=on, Authorization: Basic dXNlcjpzZWNyZXQ=",
        )

        log.write(APP, Thread("main"), error)

        val text = log.reports().single().text
        for (secret in listOf("user:secret", "lamp%20on", "csrf_123", "csrf_456", "lamp=on", "dXNlcjpzZWNyZXQ")) {
            assertFalse("$secret is still in the report", secret in text)
        }
        assertTrue("https://***@fhem.example:8083/fhem?XHR=1&cmd=***&fwcsrf=*** failed" in text)
        assertTrue("fwcsrf='***'" in text)
        assertTrue("cmd.lamp=***" in text)
        assertTrue("Authorization: Basic ***" in text)
    }

    @Test
    fun `keeps only the newest reports`() = runBlocking<Unit> {
        repeat(CrashLog.MAX_REPORTS + 2) { index ->
            log.write(APP, Thread("main"), IllegalStateException("crash $index"))
            time += Duration.ofMinutes(1)
        }

        val reports = log.reports()

        assertEquals(CrashLog.MAX_REPORTS, reports.size)
        assertTrue("crash ${CrashLog.MAX_REPORTS + 1}" in reports.first().text)
        assertTrue("crash 2" in reports.last().text)
        assertEquals(CrashLog.MAX_REPORTS, directory.listFiles()!!.size)
    }

    @Test
    fun `shortens very long reports`() = runBlocking<Unit> {
        log.write(APP, Thread("main"), IllegalStateException("x".repeat(CrashLog.MAX_LENGTH * 2)))

        val text = log.reports().single().text

        assertEquals(CrashLog.MAX_LENGTH, text.length)
        assertTrue(text.endsWith("\n[truncated]"))
    }

    @Test
    fun `deletes all reports`() = runBlocking<Unit> {
        log.write(APP, Thread("main"), IllegalStateException("first"))
        time += Duration.ofMinutes(1)
        log.write(APP, Thread("main"), IllegalStateException("second"))

        log.clear()

        assertEquals(emptyList<CrashReport>(), log.reports())
    }

    @Test
    fun `reads nothing before the first crash`() = runBlocking<Unit> {
        assertEquals(emptyList<CrashReport>(), log.reports())
    }

    @Test
    fun `writes an uncaught exception and hands it on to the handler before`() = runBlocking<Unit> {
        val original = Thread.getDefaultUncaughtExceptionHandler()
        var handedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, error -> handedOn = error }
        try {
            log.install()
            val error = IllegalStateException("uncaught")

            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread("main"), error)

            assertSame(error, handedOn)
            assertTrue("java.lang.IllegalStateException: uncaught" in log.reports().single().text)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }

    @Test
    fun `hands an uncaught exception on when the report cannot be written`() {
        // A file where the folder should be: the report cannot be written.
        directory.writeText("")
        val original = Thread.getDefaultUncaughtExceptionHandler()
        var handedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, error -> handedOn = error }
        try {
            log.install()
            val error = IllegalStateException("uncaught")

            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread("main"), error)

            assertSame(error, handedOn)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }

    private companion object {
        const val APP = "FHEM Go 0.1.0 (1)\nAndroid 14 (API 34), Test Device"
    }
}
