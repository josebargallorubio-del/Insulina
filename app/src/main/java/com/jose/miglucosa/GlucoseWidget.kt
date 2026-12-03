package com.jose.miglucosa

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.RemoteViews
import androidx.work.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GlucoseWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        render(ctx, Prefs.last(ctx), null)
        schedule(ctx)
        refreshNow(ctx)
    }

    override fun onEnabled(ctx: Context) = schedule(ctx)

    override fun onDisabled(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_REFRESH) refreshNow(ctx)
    }

    companion object {
        const val ACTION_REFRESH = "com.jose.miglucosa.REFRESH"
        private const val PERIODIC = "miglucosa-periodic"
        private val ARROWS = mapOf(1 to "↓", 2 to "↘", 3 to "→", 4 to "↗", 5 to "↑")

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<UpdateWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun refreshNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<UpdateWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("miglucosa-now", ExistingWorkPolicy.REPLACE, req)
        }

        private fun colorFor(v: Int): Int = when {
            v < 70 -> Color.parseColor("#E5484D")
            v <= 180 -> Color.parseColor("#3FBF83")
            v <= 250 -> Color.parseColor("#F0B232")
            else -> Color.parseColor("#EE6A32")
        }

        private fun openUrl(ctx: Context, path: String, code: Int): PendingIntent {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(BASE_URL + path)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        fun render(ctx: Context, j: JSONObject?, error: String?) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget)
            if (j != null && !j.isNull("v")) {
                val v = j.getInt("v")
                val col = colorFor(v)
                rv.setTextViewText(R.id.value, v.toString())
                rv.setTextColor(R.id.value, col)
                rv.setTextViewText(R.id.arrow, ARROWS[j.optInt("trend")] ?: "")
                rv.setTextColor(R.id.arrow, col)
            }
            if (j != null) {
                val next = j.optJSONObject("next")
                rv.setTextViewText(R.id.next, if (next != null) "Ahora: ${next.optString("label")}" else "¡Día completo!")
                val ageMin = if (j.isNull("t")) -1L else (System.currentTimeMillis() - j.getLong("t")) / 60000
                val age = when { ageMin < 0 -> ""; ageMin <= 1 -> "ahora"; else -> "hace $ageMin min" }
                val info = "${j.optInt("done")}/${j.optInt("total")} hecho · Monster ${j.optInt("monster")}/2 · Bici ${j.optInt("bici")}'" +
                    (if (age.isNotEmpty()) "\n$age" else "")
                rv.setTextViewText(R.id.info, if (error != null) "$info · sin conexión" else info)
                val acc = next?.optString("accion") ?: ""
                rv.setOnClickPendingIntent(R.id.btnFoto, openUrl(ctx, "/?accion=foto", 1))
                rv.setOnClickPendingIntent(R.id.btnLenta, openUrl(ctx, "/?accion=lenta", 2))
                rv.setOnClickPendingIntent(R.id.next, openUrl(ctx, if (acc.isNotEmpty()) "/?accion=$acc" else "/", 4))
            } else {
                rv.setTextViewText(R.id.next, if (error != null) error else "Abre la app y pon tu PIN")
                rv.setOnClickPendingIntent(R.id.btnFoto, openUrl(ctx, "/?accion=foto", 1))
                rv.setOnClickPendingIntent(R.id.btnLenta, openUrl(ctx, "/?accion=lenta", 2))
            }
            rv.setOnClickPendingIntent(R.id.btnApp, openUrl(ctx, "/", 3))
            // tap on the glucose number = refresh
            val refresh = Intent(ctx, GlucoseWidget::class.java).setAction(ACTION_REFRESH)
            rv.setOnClickPendingIntent(R.id.value, PendingIntent.getBroadcast(ctx, 5, refresh, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val mgr = AppWidgetManager.getInstance(ctx)
            mgr.updateAppWidget(ComponentName(ctx, GlucoseWidget::class.java), rv)
        }
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        return try {
            val j = Api.widget(ctx)
            Prefs.setLast(ctx, j)
            GlucoseWidget.render(ctx, j, null)
            Result.success()
        } catch (e: Exception) {
            GlucoseWidget.render(ctx, Prefs.last(ctx), e.message ?: "Sin conexión")
            Result.success()
        }
    }
}
