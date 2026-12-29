package com.cmdzero.bandit.ble

import android.content.Context

/**
 * Process-wide singleton holder for [BanditBleManager] so the UI, the persistent
 * [BanditBleService] keep-alive foreground service, and the 30-minute [BanditSyncWorker]
 * all share a single continuous BLE GATT connection instead of fighting over the ring's
 * single BLE slot.
 */
object BanditBleHolder {
    @Volatile
    private var instance: BanditBleManager? = null

    fun peek(): BanditBleManager? = instance

    fun get(context: Context): BanditBleManager {
        return instance ?: synchronized(this) {
            instance ?: BanditBleManager(context.applicationContext).also { instance = it }
        }
    }
}
