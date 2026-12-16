package dev.anasrizwan.weby.crash

import android.content.Context
import android.os.Build
import dev.anasrizwan.weby.BuildConfig
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.service.Notifs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Catches crashes and keeps the latest report in app-private storage. Nothing is sent automatically:
 * on the next launch the app shows the report and lets the user email it to the developer or open a
 * GitHub issue. Reports contain only app version, device model, Android version, the app's connection
 * state and the stack trace. Exception *messages* are deliberately left out, because they can contain
 * message text, numbers or names.
 */
object CrashReporter {
    private const val FILE = "crash_report.txt"
    private const val MAX_CHARS = 12_000

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(app.filesDir, FILE).writeText(build(thread, error))
                Notifs.crashReport(app)
            } catch (_: Throwable) {
                // Never let reporting hide or replace the original crash.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(ctx: Context): String? = try {
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    fun discard(ctx: Context) {
        try { File(ctx.filesDir, FILE).delete() } catch (_: Exception) {}
    }

    private fun build(thread: Thread, error: Throwable): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        return buildString {
            appendLine("Weby ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine(
                "Role ${LinkState.role.value}, link ${LinkState.transport.value.ifEmpty { "none" }}, " +
                    "status ${LinkState.remoteStatus.value}"
            )
            appendLine("Thread ${thread.name}")
            appendLine("Time $time")
            appendLine()
            append(formatTrace(error))
        }.take(MAX_CHARS)
    }

    /** Class names and stack frames only (no exception messages), including up to four causes. */
    fun formatTrace(error: Throwable): String = buildString {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 5) {
            if (depth > 0) append("Caused by: ")
            appendLine(cur.javaClass.name)
            cur.stackTrace.take(40).forEach { appendLine("    at $it") }
            cur = cur.cause
            depth++
        }
    }
}
