package app.jizhi.lite.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Calendar

/** 每天 00:05 刷新一次，保证「每日一句」跨天后自动更换。 */
object DailyRefresh {

    private const val REQ = 2001
    private const val ACTION_DAILY = "app.jizhi.lite.WIDGET_DAILY"

    fun schedule(ctx: Context) {
        val ids = AppWidgetManager.getInstance(ctx).getAppWidgetIds(
            ComponentName(ctx, PoemWidgetProvider::class.java))
        if (ids.isEmpty()) {
            cancel(ctx)
            return
        }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx)
        val next = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            am.canScheduleExactAlarms() else true
        try {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
        }
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx))
    }

    private fun pending(ctx: Context): PendingIntent {
        val i = Intent(ctx, DailyReceiver::class.java).apply {
            action = ACTION_DAILY
            data = Uri.parse("jizhilite://daily")
        }
        return PendingIntent.getBroadcast(ctx, REQ, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        WidgetTasks.execute(ctx, goAsync()) { app ->
            try {
                PoemWidgetProvider.refreshAll(app)
            } finally {
                DailyRefresh.schedule(app)
            }
        }
    }
}
