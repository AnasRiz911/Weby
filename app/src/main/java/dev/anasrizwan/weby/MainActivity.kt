package dev.anasrizwan.weby

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import dev.anasrizwan.weby.core.LinkState
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.core.Role
import dev.anasrizwan.weby.service.LinkService
import dev.anasrizwan.weby.ui.WebyRoot
import dev.anasrizwan.weby.ui.WebyTheme
import dev.anasrizwan.weby.update.UpdateController
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WebyTheme { WebyRoot() } }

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
