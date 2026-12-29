package com.cmdzero.bandit.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.cmdzero.bandit.MainActivity
import com.cmdzero.bandit.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class BanditWidgetKind(val defaultW: Int, val defaultH: Int) {
    OVERVIEW(320, 172),
    VITALS(172, 172),
    STRIP(320, 74)
}

object BanditWidgetUpdater {
    fun requestPinWidget(context: Context, kind: BanditWidgetKind): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val cls = when (kind) {
            BanditWidgetKind.OVERVIEW -> BanditOverviewWidgetProvider::class.java
            BanditWidgetKind.VITALS -> BanditVitalsWidgetProvider::class.java
            BanditWidgetKind.STRIP -> BanditStripWidgetProvider::class.java
        }
        return runCatching {
            mgr.requestPinAppWidget(ComponentName(context, cls), null, null)
        }.getOrDefault(false)
    }

    fun refreshAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        listOf(
            BanditOverviewWidgetProvider::class.java to BanditWidgetKind.OVERVIEW,
            BanditVitalsWidgetProvider::class.java to BanditWidgetKind.VITALS,
            BanditStripWidgetProvider::class.java to BanditWidgetKind.STRIP
        ).forEach { (cls, kind) ->
            val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isNotEmpty()) {
                updateWidgetsAsync(context.applicationContext, mgr, ids, kind)
            }
        }
    }

    fun updateWidgetsAsync(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetIds: IntArray,
        kind: BanditWidgetKind,
        pendingResult: android.content.BroadcastReceiver.PendingResult? = null
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snap = BanditWidgetRenderer.loadSnapshot(context)
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val clickPi = PendingIntent.getActivity(
                    context,
                    kind.ordinal + 400,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                for (id in appWidgetIds) {
                    val opts = mgr.getAppWidgetOptions(id)
                    val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: kind.defaultW
                    val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: kind.defaultH

                    val bmp = when (kind) {
                        BanditWidgetKind.OVERVIEW -> BanditWidgetRenderer.renderOverviewBitmap(context, wDp, hDp, snap)
                        BanditWidgetKind.VITALS -> BanditWidgetRenderer.renderVitalsBitmap(context, wDp, hDp, snap)
                        BanditWidgetKind.STRIP -> BanditWidgetRenderer.renderStripBitmap(context, wDp, hDp, snap)
                    }

                    val views = RemoteViews(context.packageName, R.layout.widget_bandit_canvas).apply {
                        setImageViewBitmap(R.id.widget_canvas_image, bmp)
                        setOnClickPendingIntent(R.id.widget_root, clickPi)
                    }
                    mgr.updateAppWidget(id, views)
                }
            } catch (_: Throwable) {
                // Keep previous widget render on transient failure
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

abstract class BaseBanditWidgetProvider(private val kind: BanditWidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        BanditWidgetUpdater.updateWidgetsAsync(context.applicationContext, appWidgetManager, appWidgetIds, kind, pending)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pending = goAsync()
        BanditWidgetUpdater.updateWidgetsAsync(context.applicationContext, appWidgetManager, intArrayOf(appWidgetId), kind, pending)
    }
}

class BanditOverviewWidgetProvider : BaseBanditWidgetProvider(BanditWidgetKind.OVERVIEW)
class BanditVitalsWidgetProvider : BaseBanditWidgetProvider(BanditWidgetKind.VITALS)
class BanditStripWidgetProvider : BaseBanditWidgetProvider(BanditWidgetKind.STRIP)
