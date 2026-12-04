package com.tlrecord.app.record

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tlrecord.app.container

/** Picks up watching again after a reboot or an app update, if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val state = context.container.store.state.value
        if (state.settings.monitoring && state.profiles.isNotEmpty()) RecorderService.sync(context)
    }
}
