package com.cmdzero.bandit.ble

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cmdzero.bandit.data.BanditPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Re-attaches BanditBleService automatically after phone reboot if a ring is paired. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val s = BanditPreferences(context).settingsFlow.first()
                if (s.autoReconnect && s.savedRingAddress != null) {
                    BanditBleService.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
