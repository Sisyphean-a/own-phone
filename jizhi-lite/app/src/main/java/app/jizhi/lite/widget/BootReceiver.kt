package app.jizhi.lite.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                WidgetTasks.execute(ctx, goAsync()) { app ->
                    DailyRefresh.schedule(app)
                    PoemWidgetProvider.refreshAll(app)
                }
            }
        }
    }
}
