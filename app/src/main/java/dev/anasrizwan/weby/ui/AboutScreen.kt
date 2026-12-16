package dev.anasrizwan.weby.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItemDefaults
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.BuildConfig
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Links
import dev.anasrizwan.weby.update.UpdateController
import dev.anasrizwan.weby.update.UpdateState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by UpdateController.state.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Weby", style = MaterialTheme.typography.displaySmall)
                Text("Calls, messages and OTPs from any of your devices, through one SIM.", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        SectionCard("Updates", Icons.Rounded.SystemUpdate) {
            AnimatedContent(targetState = update, label = "update") { s ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (s) {
                        is UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LoadingIndicator(Modifier.size(40.dp))
                            Text("Checking…")
                        }
                        is UpdateState.Available -> {
                            Text("Weby ${s.info.versionName} is available.", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { scope.launch { UpdateController.download(ctx, s.info) } }) { Text("Download and install") }
                        }
                        is UpdateState.Downloading -> {
                            Text("Downloading ${s.info.versionName}…")
                            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        }
                        is UpdateState.Ready -> {
                            Text("Weby ${s.info.versionName} is ready to install.")
                            Button(onClick = {
                                if (!UpdateController.install(ctx, s.file)) LinkState.toast("Allow installs from Weby, then tap Install again.")
                            }) { Text("Install") }
                        }
                        is UpdateState.UpToDate -> {
                            Text("You're up to date.", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Last checked ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.checkedAt))}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { scope.launch { UpdateController.check(silent = false) } }) { Text("Check again") }
                        }
                        is UpdateState.Failed -> {
                            Text(s.message, color = MaterialTheme.colorScheme.error)
                            Button(onClick = { scope.launch { UpdateController.check(silent = false) } }) { Text("Try again") }
                        }
                        UpdateState.Idle -> {
                            Text(
                                "Weby checks for new versions automatically and tells you when one is published.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { scope.launch { UpdateController.check(silent = false) } }) { Text("Check for updates") }
                        }
                    }
                }
            }
        }

        SectionCard("Developer", Icons.Rounded.Person) {
            Text(BuildConfig.DEVELOPER_NAME, style = MaterialTheme.typography.titleLarge)
            Text("Designed and built by ${BuildConfig.DEVELOPER_NAME}.", style = MaterialTheme.typography.bodyMedium)
            LinkRow("GitHub profile", Links.DEVELOPER) { openUrl(ctx, Links.DEVELOPER) }
            LinkRow("Source code and releases", Links.REPO) { openUrl(ctx, Links.REPO) }
            LinkRow(BuildConfig.SUPPORT_EMAIL, "Contact and support") { sendEmail(ctx, BuildConfig.SUPPORT_EMAIL, "Weby ${BuildConfig.VERSION_NAME} support") }
            LinkRow("Report a problem", "Opens a GitHub issue") { openUrl(ctx, Links.ISSUES) }
        }

        SectionCard("Legal", Icons.Rounded.Description) {
            LinkRow("Privacy policy", "What Weby does with your data") { openUrl(ctx, Links.PRIVACY) }
            LinkRow("Terms of use", "Please read before using Weby") { openUrl(ctx, Links.TERMS) }
            LinkRow("Open-source license", "MIT") { openUrl(ctx, Links.LICENSE) }
        }

        SectionCard("How your data is handled", Icons.Rounded.Info) {
            Text(
                "Weby talks only between your own devices over your local network, encrypted with keys created when you pair. There are no Weby servers and no accounts, analytics or ads. The app contacts GitHub only to check for updates. If Weby crashes it offers to send a report, and sends nothing unless you choose.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
