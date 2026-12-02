package app.jizhi.lite.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.widget.RemoteViews
import app.jizhi.lite.DetailActivity
import app.jizhi.lite.R
import app.jizhi.lite.data.Quote
import java.util.concurrent.ConcurrentHashMap

class PoemWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        WidgetTasks.execute(ctx, goAsync()) { app ->
            val quote = QuoteStore.current(app)
            ids.forEach { render(app, mgr, it, quote, force = true) }
            DailyRefresh.schedule(app)
        }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        WidgetTasks.execute(ctx, goAsync()) { app -> render(app, mgr, id) }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { rendered.remove(it) }
    }

    override fun onDisabled(ctx: Context) {
        rendered.clear()
        DailyRefresh.cancel(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == ACTION_NEXT) {
            WidgetTasks.execute(ctx, goAsync()) { app ->
                QuoteStore.next(app)
                refreshAll(app)
            }
        } else {
            super.onReceive(ctx, intent)
        }
    }

    companion object {
        const val ACTION_NEXT = "app.jizhi.lite.WIDGET_NEXT"
        private data class RenderKey(val quote: Quote, val width: Int, val bodySp: Float, val scale: Float)
        private val rendered = ConcurrentHashMap<Int, RenderKey>()

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PoemWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val quote = QuoteStore.current(ctx)
            ids.forEach { render(ctx, mgr, it, quote) }
        }

        fun render(ctx: Context, mgr: AppWidgetManager, id: Int,
                   quote: Quote = QuoteStore.current(ctx), force: Boolean = false) {
            val q = quote
            val opts = mgr.getAppWidgetOptions(id)
            val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val dm = ctx.resources.displayMetrics
            val padPx = (14 * dm.density).toInt()
            val textWidth = ((minW * dm.density).toInt() - padPx * 2).coerceAtLeast(120)

            val bodySp = when {
                minW >= 300 -> 17f
                minW >= 220 -> 15f
                else -> 13f
            }
            val key = RenderKey(q, textWidth, bodySp, dm.scaledDensity)
            if (!force && rendered[id] == key) return
            val views = RemoteViews(ctx.packageName, R.layout.widget_poem)

            views.setImageViewBitmap(
                R.id.widgetBody,
                WidgetRenderer.render(ctx, q.text, bodySp, WidgetRenderer.COLOR_LIGHT,
                    Layout.Alignment.ALIGN_CENTER, textWidth)
            )
            val author = q.author()
            val sub = buildString {
                append('\u300a').append(q.title()).append('\u300b')
                if (author.isNotBlank()) append(' ').append(author)
            }
            views.setImageViewBitmap(
                R.id.widgetSource,
                WidgetRenderer.render(ctx, sub, (bodySp - 4f).coerceAtLeast(9f),
                    WidgetRenderer.COLOR_LIGHT, Layout.Alignment.ALIGN_CENTER, textWidth)
            )

            // 点诗句换一句；点出处打开对应篇目
            views.setOnClickPendingIntent(R.id.widgetRoot, nextIntent(ctx))
            views.setOnClickPendingIntent(R.id.widgetBody, nextIntent(ctx))
            views.setOnClickPendingIntent(R.id.widgetSource, openIntent(ctx, q.workId))
            mgr.updateAppWidget(id, views)
            rendered[id] = key
        }

        private fun nextIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, PoemWidgetProvider::class.java).apply {
                action = ACTION_NEXT
                data = Uri.parse("jizhilite://next")
            }
            return PendingIntent.getBroadcast(ctx, 1001, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** 将篇目 ID 放入 data，避免不同篇目的跳转复用同一 PendingIntent。 */
        private fun openIntent(ctx: Context, workId: String): PendingIntent {
            val i = Intent(ctx, DetailActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(DetailActivity.EXTRA_WORK_ID, workId)
                // data 必须唯一，否则不同 workId 会被视为同一个 PendingIntent 而复用旧 extras
                data = Uri.parse("jizhilite://work/" + workId)
            }
            return PendingIntent.getActivity(ctx, 1002, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
