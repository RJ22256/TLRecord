package com.tlrecord.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.AppRoot
import com.tlrecord.app.ui.LaunchRequest
import com.tlrecord.app.ui.theme.TLRecordTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_PROFILE = "com.tlrecord.OPEN_PROFILE"
        /** Used by the screenshot script: "home", "library" or "settings". */
        const val EXTRA_SCREEN = "tlrecord.screen"
        /** Debug builds only: fill the app with sample data for screenshots. */
        const val EXTRA_DEMO = "tlrecord.demo"
    }

    private val requests = MutableStateFlow<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_DEMO, false)) DemoData.seed(this)
        handle(intent)

        setContent {
            val state by container.store.state.collectAsStateWithLifecycle()
            TLRecordTheme(state.settings.theme) {
                AppRoot(requests = requests, onRequestHandled = { requests.value = null })
            }
        }

        val state = container.store.state.value
        if (state.settings.monitoring && state.profiles.isNotEmpty()) RecorderService.sync(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val request = when {
            intent.action == Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { LaunchRequest.Shared(it) }
            intent.hasExtra(EXTRA_OPEN_PROFILE) -> intent.getStringExtra(EXTRA_OPEN_PROFILE)?.let { LaunchRequest.OpenProfile(it) }
            intent.hasExtra(EXTRA_SCREEN) -> intent.getStringExtra(EXTRA_SCREEN)?.let { LaunchRequest.OpenTab(it) }
            else -> null
        }
        if (request != null) requests.value = request
    }
}
