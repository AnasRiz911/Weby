package dev.anasrizwan.weby

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import dev.anasrizwan.weby.ui.UiNav
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.service.LinkService
import dev.anasrizwan.weby.ui.WebyRoot
import dev.anasrizwan.weby.ui.WebyTheme
import dev.anasrizwan.weby.update.UpdateController
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_THREAD = "open_thread" }

    private fun routeIntent(i: Intent?) {
        i?.getStringExtra(EXTRA_THREAD)?.let { UiNav.openThread.value = it; i.removeExtra(EXTRA_THREAD) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WebyTheme { WebyRoot() } }

        routeIntent(intent)
        val role = Prefs.role
        if (role == Role.REMOTE || (role == Role.HOST && Prefs.sharingEnabled)) LinkService.start(this)

        // Prompt about new builds every time the app opens.
        lifecycleScope.launch { UpdateController.check(silent = true) }
    }

    override fun onStart() {
        super.onStart()
        LinkState.appVisible = true
    }

    override fun onStop() {
        super.onStop()
        LinkState.appVisible = false
    }
}
