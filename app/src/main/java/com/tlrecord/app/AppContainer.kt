package com.tlrecord.app

import android.app.Application
import android.content.Context
import android.os.Environment
import android.os.PowerManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.tlrecord.app.data.Store
import com.tlrecord.app.pro.ProStore
import com.tlrecord.app.pro.createProStore
import com.tlrecord.app.record.Library
import com.tlrecord.app.record.LiveRecorder
import com.tlrecord.app.record.Remuxer
import com.tlrecord.app.record.VideoLinks
import com.tlrecord.app.tiktok.TikTokClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Hand-wired dependencies; one instance per process. */
class AppContainer(private val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val store = Store(File(context.filesDir, "tlrecord.json"), scope)

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    /** For long downloads: no overall time limit, but give up if the stream goes silent. */
    private val streamHttp: OkHttpClient = http.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val tiktok = TikTokClient(http, sessionId = { store.settings.sessionId })

    val recordingsDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: File(context.filesDir, "Movies")
            return File(base, "TLRecord").apply { mkdirs() }
        }

    val remuxer = Remuxer(context)

    val recorder = LiveRecorder(
        store = store,
        tiktok = tiktok,
        streamHttp = streamHttp,
        links = VideoLinks(streamHttp),
        directory = { recordingsDir },
        remuxer = remuxer,
        scope = scope,
    )

    val library = Library(context, store) { recordingsDir }

    val pro: ProStore = createProStore(context, store)

    /** Wake-ups from [com.tlrecord.app.record.MonitorAlarmReceiver] for the watch loop. */
    val monitorTicks = Channel<Unit>(Channel.CONFLATED)

    /** Held only while a check is running, so the phone can sleep between checks. */
    val checkLock: PowerManager.WakeLock by lazy {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TLRecord:check")
            .apply { setReferenceCounted(false) }
    }

    @Volatile
    var serviceRunning: Boolean = false

    /** Set by the screenshot script so the monitor shows sample data instead of calling TikTok. */
    @Volatile
    var demoMode: Boolean = false
}

class TLRecordApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /** Coil loader that can also show a frame from a local video as its thumbnail. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(VideoFrameDecoder.Factory()) }
        .crossfade(true)
        .build()
}

val Context.container: AppContainer get() = (applicationContext as TLRecordApp).container
