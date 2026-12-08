package com.tlrecord.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.AppRoot
import com.tlrecord.app.ui.LaunchRequest
import com.tlrecord.app.ui.glass.LiquidGlass
import com.tlrecord.app.ui.theme.TLRecordTheme
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_PROFILE = "com.tlrecord.OPEN_PROFILE"
        /** Used by the screenshot script: "home", "library" or "settings". */
        const val EXTRA_SCREEN = "tlrecord.screen"
        /** Debug builds only: fill the app with sample data for screenshots. */
        const val EXTRA_DEMO = "tlrecord.demo"
        /** Opens the TLRecord Pro sheet (from the "not recording" notification). */
        const val EXTRA_SHOW_PRO = "tlrecord.pro"
        /** Debug builds only: convert the FLV at this path to MP4 (used by CI). */
        const val EXTRA_CONVERT = "tlrecord.convert"
        /** Debug builds only: true draws the blurred glass instead of liquid glass (CI compares the two). */
        const val EXTRA_NO_LIQUID = "tlrecord.noliquid"
        /** Debug builds only: which tab bar glass is liquid (LiquidGlass.parts), and draw logging. */
        const val EXTRA_LIQUID_PARTS = "tlrecord.liquidparts"
        const val EXTRA_GLASS_TRACE = "tlrecord.glasstrace"
    }

    private val requests = MutableStateFlow<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_DEMO, false)) DemoData.seed(this)
        if (BuildConfig.DEBUG) {
            LiquidGlass.turnedOff = intent.getBooleanExtra(EXTRA_NO_LIQUID, false)
            LiquidGlass.parts = intent.getIntExtra(EXTRA_LIQUID_PARTS, 7)
            LiquidGlass.trace = intent.getBooleanExtra(EXTRA_GLASS_TRACE, false)
        }
        debugConvert(intent)
        handle(intent)

        setContent {
            val state by container.store.state.collectAsStateWithLifecycle()
            TLRecordTheme(state.settings.theme) {
                AppRoot(requests = requests, onRequestHandled = { requests.value = null })
            }
        }

        val state = container.store.state.value
        if (state.settings.monitoring && state.profiles.isNotEmpty()) RecorderService.sync(this)
        container.pro.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        debugConvert(intent)
        handle(intent)
    }

    private fun debugConvert(intent: Intent?) {
        val path = intent?.getStringExtra(EXTRA_CONVERT) ?: return
        if (!BuildConfig.DEBUG) return
        lifecycleScope.launch {
            val input = File(path)
            val duration = container.remuxer.toMp4(input, File(input.parentFile, input.nameWithoutExtension + ".mp4"))
            Log.i("TLRecord", "convert test: ${input.name} -> ${duration ?: "failed"} ms")
        }
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val request = when {
            intent.action == Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { LaunchRequest.Shared(it) }
            intent.getBooleanExtra(EXTRA_SHOW_PRO, false) -> LaunchRequest.ShowPro
            intent.hasExtra(EXTRA_OPEN_PROFILE) -> intent.getStringExtra(EXTRA_OPEN_PROFILE)?.let { LaunchRequest.OpenProfile(it) }
            intent.hasExtra(EXTRA_SCREEN) -> intent.getStringExtra(EXTRA_SCREEN)?.let { LaunchRequest.OpenTab(it) }
            else -> null
        }
        if (request != null) requests.value = request
    }
}
