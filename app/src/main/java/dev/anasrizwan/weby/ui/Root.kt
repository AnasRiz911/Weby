package dev.anasrizwan.weby.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.service.LinkService
import dev.anasrizwan.weby.update.UpdateController
import dev.anasrizwan.weby.update.UpdateState
import kotlinx.coroutines.launch

/** Phone permissions the SIM phone needs. */
fun hostPermissions(): List<String> = buildList {
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.ANSWER_PHONE_CALLS)
    add(Manifest.permission.READ_PHONE_STATE)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.RECEIVE_SMS)
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.SEND_SMS)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
}

fun remotePermissions(): List<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.READ_PHONE_STATE)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
}

fun missingPermissions(ctx: Context, wanted: List<String>): List<String> =
    wanted.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }

@Composable
fun WebyRoot() {
    val role by LinkState.role.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { LinkState.toasts.collect { snackbar.showSnackbar(it) } }
    val liveCall by LinkState.call.collectAsStateWithLifecycle()
    val appCtx = LocalContext.current
    LaunchedEffect(liveCall.state, role) {
        if (role == Role.REMOTE && liveCall.state != "idle") CallActivity.launch(appCtx)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = role == Role.NONE,
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(initialScale = 0.94f, animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))) togetherWith
                    fadeOut(spring(stiffness = Spring.StiffnessMedium))
            },
            label = "root",
        ) { onboarding ->
            if (onboarding) Onboarding() else MainScaffold(snackbar)
        }
    }
    UpdatePrompt()
    CrashPrompt()
}

// ---- First run: choose what this device is -----------------------------------------------------
@Composable
private fun Onboarding() {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf<Role?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        chosen?.let { r ->
            Prefs.role = r
            LinkService.start(ctx)
        }
    }

    fun choose(role: Role) {
        chosen = role
        val wanted = if (role == Role.HOST) hostPermissions() else remotePermissions()
        val missing = missingPermissions(ctx, wanted)
        if (missing.isEmpty()) {
            Prefs.role = role
            LinkService.start(ctx)
        } else {
            launcher.launch(missing.toTypedArray())
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Welcome to Weby", style = MaterialTheme.typography.displaySmall)
        Text(
            "Use one phone's SIM from all your devices, over your own Wi-Fi. What is this device?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        RoleCard(
            icon = Icons.Rounded.SimCard,
            title = "This phone has the SIM",
            body = "Shares calls, SMS and OTPs with your other devices. Keep it powered and on Wi-Fi.",
            onClick = { choose(Role.HOST) },
        )
        RoleCard(
            icon = Icons.Rounded.PhoneAndroid,
            title = "I'll use another phone's SIM",
            body = "Dial, read messages and receive OTPs here using the SIM phone.",
            onClick = { choose(Role.REMOTE) },
        )
        Text(
            "Install Weby on each device, set one as the SIM phone and the rest as remotes, then pair them with a one-time code.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RoleCard(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    ElevatedCard(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier.fillMaxWidth().pressScale(source, 0.97f),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, null, Modifier.padding(16.dp).size(32.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- Main shell --------------------------------------------------------------------------------
private enum class Tab(val label: String, val icon: ImageVector) {
    Status("Status", Icons.Rounded.Router),
    Calls("Calls", Icons.Rounded.Call),
    Messages("Messages", Icons.AutoMirrored.Rounded.Chat),
    Devices("Devices", Icons.Rounded.Devices),
    About("About", Icons.Rounded.Info),
}

@Composable
private fun MainScaffold(snackbar: SnackbarHostState) {
    val role by LinkState.role.collectAsStateWithLifecycle()
    val tabs = if (role == Role.HOST) listOf(Tab.Status, Tab.Devices, Tab.About)
    else listOf(Tab.Calls, Tab.Messages, Tab.Devices, Tab.About)
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, tabs.lastIndex)
    LaunchedEffect(tabs) {
        UiNav.openThread.collect {
            if (it != null) {
                val i = tabs.indexOf(Tab.Messages)
                if (i >= 0) selected = i
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(title = { Text("Weby", fontWeight = FontWeight.ExtraBold) })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = i == index,
                        onClick = { selected = i },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = tabs[index],
            modifier = Modifier.padding(padding),
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(initialScale = 0.95f, animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))) togetherWith
                    fadeOut(spring(stiffness = Spring.StiffnessMedium))
            },
            label = "tabs",
        ) { tab ->
            when (tab) {
                Tab.Status -> HostStatusScreen()
                Tab.Calls -> CallsHub()
                Tab.Messages -> MessagesScreen()
                Tab.Devices -> DevicesScreen()
                Tab.About -> AboutScreen()
            }
        }
    }
}

// ---- Update prompt: shown whenever a newer build is published ----------------------------------
@Composable
fun UpdatePrompt() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by UpdateController.state.collectAsStateWithLifecycle()
    var dismissedCode by rememberSaveable { mutableIntStateOf(0) }

    when (val s = state) {
        is UpdateState.Available -> if (dismissedCode != s.info.versionCode) {
            AlertDialog(
                onDismissRequest = { dismissedCode = s.info.versionCode },
                title = { Text("Update available") },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Weby ${s.info.versionName}" + if (s.info.prerelease) " (pre-release)" else "", style = MaterialTheme.typography.titleMedium)
                        if (s.info.notes.isNotBlank()) Text(s.info.notes, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = { Button(onClick = { scope.launch { UpdateController.download(ctx, s.info) } }) { Text("Update now") } },
                dismissButton = { TextButton(onClick = { dismissedCode = s.info.versionCode }) { Text("Later") } },
            )
        }
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading ${s.info.versionName}") },
            text = { LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {},
        )
        is UpdateState.Ready -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Ready to install") },
            text = { Text("Weby ${s.info.versionName} has been downloaded. Android will ask you to confirm the install; your pairings and messages are kept.") },
            confirmButton = {
                Button(onClick = {
                    if (!UpdateController.install(ctx, s.file)) {
                        LinkState.toast("Allow installs from Weby, then come back and tap Install again.")
                    }
                }) { Text("Install") }
            },
        )
        else -> {}
    }
}
