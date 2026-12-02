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

class PoemWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(ctx, mgr, it) }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        render(ctx, mgr, id)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_NEXT) {
            QuoteStore.next(ctx)
            refreshAll(ctx)
        }
    }

    companion object {
        const val ACTION_NEXT = "app.jizhi.lite.WIDGET_NEXT"

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PoemWidgetProvider::class.java))
            ids.forEach { render(ctx, mgr, it) }
        }

        fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val q = try { QuoteStore.current(ctx) } catch (e: Throwable) { return }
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
        }

        private fun nextIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, PoemWidgetProvider::class.java).apply {
                action = ACTION_NEXT
                data = Uri.parse("jizhilite://next")
            }
            return PendingIntent.getBroadcast(ctx, 1001, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** 带上名句对应的篇目 id；requestCode 用 startup 保证换句后 pendingIntent 会重建。 */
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
