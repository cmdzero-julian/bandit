package com.cmdzero.bandit.health

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cmdzero.bandit.MainActivity
import com.cmdzero.bandit.R

object BatteryNotifier {
    private const val CHANNEL_BATTERY = "bandit_battery"
    private const val CHANNEL_VITALS = "bandit_vitals"
    private const val CHANNEL_INSIGHTS = "bandit_insights"

    private const val NOTIF_ID_BATTERY = 1042
    private const val NOTIF_ID_HR = 1043
    private const val NOTIF_ID_MORNING = 1044
    private const val NOTIF_ID_MISSED_SYNC = 1045
    private const val NOTIF_ID_WORKOUT = 1046

    const val LOW_THRESHOLD_PCT = 20
    const val RESET_THRESHOLD_PCT = 25

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_BATTERY,
                    "Ring Battery Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when your smart ring battery drops to 20% or below."
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_VITALS,
                    "Heart Rate Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "High and low heart rate threshold notifications from your ring."
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_INSIGHTS,
                    "Daily Brief & Activity Nudges",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Morning sleep summary, missed-sync watchdog, and workout reminders."
                }
            )
        }
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun post(context: Context, channelId: String, notifId: Int, title: String, body: String, priority: Int = NotificationCompat.PRIORITY_DEFAULT) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent(context))
            .setPriority(priority)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun sendLowBatteryAlert(context: Context, batteryPercent: Int, ringName: String = "Anko Ring") {
        post(
            context = context,
            channelId = CHANNEL_BATTERY,
            notifId = NOTIF_ID_BATTERY,
            title = "$ringName battery low ($batteryPercent%)",
            body = "Pop your ring on its charging case soon so overnight sleep and HR tracking don't stop."
        )
    }

    fun sendHighHrAlert(context: Context, bpm: Int, threshold: Int, ringName: String = "Anko Ring") {
        post(
            context = context,
            channelId = CHANNEL_VITALS,
            notifId = NOTIF_ID_HR,
            title = "High heart rate ($bpm bpm)",
            body = "$ringName recorded $bpm bpm (above your $threshold bpm alert) outside an active workout.",
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun sendLowHrAlert(context: Context, bpm: Int, threshold: Int, ringName: String = "Anko Ring") {
        post(
            context = context,
            channelId = CHANNEL_VITALS,
            notifId = NOTIF_ID_HR,
            title = "Low heart rate ($bpm bpm)",
            body = "$ringName recorded $bpm bpm (below your $threshold bpm alert).",
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun sendMorningBrief(context: Context, sleepMinutes: Int, deepPct: Int, rhrBpm: Int?) {
        val h = sleepMinutes / 60
        val m = sleepMinutes % 60
        val rhrPart = rhrBpm?.let { " · RHR $it bpm" } ?: ""
        post(
            context = context,
            channelId = CHANNEL_INSIGHTS,
            notifId = NOTIF_ID_MORNING,
            title = "Morning Brief · ${h}h ${m}m sleep",
            body = "Deep sleep $deepPct%$rhrPart. Overnight data synced to Google Health."
        )
    }

    fun sendMissedSyncAlert(context: Context, ringName: String, hoursSinceSync: Long) {
        post(
            context = context,
            channelId = CHANNEL_INSIGHTS,
            notifId = NOTIF_ID_MISSED_SYNC,
            title = "$ringName hasn't synced in ${hoursSinceSync}h",
            body = "Check that Bluetooth is on and your ring is nearby or off its charger."
        )
    }

    fun sendAutoWorkoutNudge(context: Context, stepBurst: Int) {
        post(
            context = context,
            channelId = CHANNEL_INSIGHTS,
            notifId = NOTIF_ID_WORKOUT,
            title = "Active movement detected (+$stepBurst steps)",
            body = "Open Bandit and use Log Past (4h) to tag this session in Google Health."
        )
    }
}
