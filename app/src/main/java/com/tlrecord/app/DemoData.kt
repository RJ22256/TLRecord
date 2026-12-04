package com.tlrecord.app

import android.content.Context
import com.tlrecord.app.data.LiveStatus
import com.tlrecord.app.data.PersistedState
import com.tlrecord.app.data.Profile
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingProgress
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import java.io.File

/**
 * Sample creators and recordings for screenshots, used only by debug builds when launched with
 * `--ez tlrecord.demo true`. Nothing here talks to TikTok; the names are made up.
 */
object DemoData {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    fun seed(context: Context) {
        val c = context.container
        c.demoMode = true
        val now = System.currentTimeMillis()
        val profiles = listOf(
            Profile("nightdrive.fm", "Night Drive FM", addedAt = now - 30 * HOUR, lastLiveAt = now),
            Profile("studio.kai", "Kai in the Studio", addedAt = now - 20 * HOUR, lastLiveAt = now),
            Profile("luna.makes", "Luna Makes", addedAt = now - 50 * HOUR, lastLiveAt = now - 2 * HOUR),
            Profile("chef.marco", "Chef Marco", addedAt = now - 70 * HOUR, lastLiveAt = now - 26 * HOUR),
            Profile("pixel.paws", "Pixel & Paws", addedAt = now - 90 * HOUR, lastLiveAt = now - 4 * 24 * HOUR),
            Profile("coastline.walks", "Coastline Walks", addedAt = now - 2 * HOUR),
        )
        val owners = listOf("luna.makes", "chef.marco", "nightdrive.fm", "pixel.paws", "luna.makes", "studio.kai")
        val titles = listOf(
            "Building a walnut cabinet from scratch",
            "Sunday pasta night + Q&A",
            "Synthwave till sunrise, part 1",
            "",
            "Live sewing: the linen jacket",
            "Beat-making session, new EP",
        )
        val files = c.recordingsDir.listFiles().orEmpty().filter { it.extension == "mp4" }.sortedBy { it.name }
        val saved = files.mapIndexed { i, f ->
            val start = now - (i + 1) * 9 * HOUR
            val duration = (38 + i * 17) * MINUTE
            Recording(
                id = "demo-$i",
                username = owners[i % owners.size],
                title = titles[i % titles.size],
                filePath = f.absolutePath,
                startedAt = start,
                endedAt = start + duration,
                durationMs = duration,
                sizeBytes = duration / MINUTE * 9_400_000L,
                state = RecordingState.READY,
                source = if (i == 3) RecordingSource.LINK else RecordingSource.LIVE,
            )
        }
        val live = Recording(
            id = "demo-live",
            username = "nightdrive.fm",
            title = "Late night synthwave set",
            filePath = File(c.recordingsDir, "nightdrive.fm_demo.flv").absolutePath,
            startedAt = now - 23 * MINUTE,
            state = RecordingState.RECORDING,
        )
        c.store.update {
            PersistedState(
                profiles = profiles,
                recordings = listOf(live) + saved,
                settings = it.settings.copy(monitoring = true, proUnlocked = false),
            )
        }
        c.store.setProgress(RecordingProgress(live.id, live.username, 348L * 1024 * 1024, live.startedAt))
        c.store.setLive(LiveStatus("nightdrive.fm", true, "1", "Late night synthwave set", 1843))
        c.store.setLive(LiveStatus("studio.kai", true, "2", "Mixing the new EP, come hang", 412, waitingForPro = true))
        c.store.setLive(LiveStatus("luna.makes", false, checkedAt = now - 20_000))
        c.store.setLive(LiveStatus("chef.marco", false, checkedAt = now - 35_000))
        c.store.setLive(LiveStatus("pixel.paws", false, checkedAt = now - 50_000))
        c.store.setLive(LiveStatus("coastline.walks", false, checkedAt = now - 15_000))
    }
}
