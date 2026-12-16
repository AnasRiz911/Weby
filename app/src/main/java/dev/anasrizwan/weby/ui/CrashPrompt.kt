package dev.anasrizwan.weby.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.anasrizwan.weby.BuildConfig
import dev.anasrizwan.weby.core.Clip
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Links
import dev.anasrizwan.weby.crash.CrashReporter

/** Shown on the next launch after a crash. Nothing is sent unless the user taps Email or GitHub. */
@Composable
fun CrashPrompt() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(CrashReporter.pending(ctx)) }
    val r = report ?: return

    fun done() {
        CrashReporter.discard(ctx)
        report = null
    }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Weby crashed last time") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Please send this report so the developer can fix it. It contains only the app version, device model, Android version and technical error details. It never includes your messages, contacts, call history or phone numbers. Nothing is sent unless you choose.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
                    Text(
                        r,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    if (!emailReport(ctx, r)) {
                        Clip.copy(ctx, r)
                        LinkState.toast("No email app found. The report was copied; send it to ${BuildConfig.SUPPORT_EMAIL}.")
                    }
                    done()
                }) { Text("Email") }
                TextButton(onClick = {
                    openUrl(ctx, issueUrl(r))
                    done()
                }) { Text("GitHub") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    Clip.copy(ctx, r)
                    LinkState.toast("Report copied")
                }) { Text("Copy") }
                TextButton(onClick = { done() }) { Text("Discard") }
            }
        },
    )
}

private fun emailReport(ctx: android.content.Context, report: String): Boolean = try {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.SUPPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "Weby ${BuildConfig.VERSION_NAME} crash report")
        .putExtra(Intent.EXTRA_TEXT, "What were you doing when it crashed? (optional)\n\n\n--- crash report ---\n" + report.take(9000))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(intent)
    true
} catch (_: Exception) {
    false
}

private fun issueUrl(report: String): String {
    val title = report.lineSequence().firstOrNull { it.contains("Exception") || it.contains("Error") }?.trim()?.take(80) ?: "crash"
    return "${Links.REPO}/issues/new?template=crash_report.yml" +
        "&title=${Uri.encode("Crash: $title")}" +
        "&report=${Uri.encode(report.take(4500))}"
}
