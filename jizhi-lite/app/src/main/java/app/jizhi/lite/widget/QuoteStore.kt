package app.jizhi.lite.widget

import android.content.Context
import app.jizhi.lite.data.Quote
import app.jizhi.lite.data.Repository
import java.util.concurrent.ThreadLocalRandom

/** 每日本句和手动换句共用原有偏好键；查询不加载篇目、作者或整张名句表。 */
object QuoteStore {
    private const val PREF = "widget"
    private const val K_INDEX = "quote_index"
    private const val K_DAY = "quote_day"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun today(): Int {
        val calendar = java.util.Calendar.getInstance()
        return calendar.get(java.util.Calendar.YEAR) * 1000 + calendar.get(java.util.Calendar.DAY_OF_YEAR)
    }

    @Synchronized
    fun current(ctx: Context): Quote {
        val count = Repository.quoteCount(ctx)
        check(count > 0) { "内置名句为空" }
        val preferences = prefs(ctx)
        val day = today()
        val saved = preferences.getInt(K_INDEX, -1)
        val index = if (saved < 0 || preferences.getInt(K_DAY, -1) != day) {
            Math.floorMod(day, count)
        } else saved % count
        val quote = Repository.quote(ctx, index)
        if (saved != index || preferences.getInt(K_DAY, -1) != day) {
            preferences.edit().putInt(K_INDEX, index).putInt(K_DAY, day).apply()
        }
        return quote
    }

    @Synchronized
    fun next(ctx: Context): Quote {
        current(ctx)
        val count = Repository.quoteCount(ctx)
        val preferences = prefs(ctx)
        val current = preferences.getInt(K_INDEX, 0)
        val index = if (count > 1) (current + 1 + ThreadLocalRandom.current().nextInt(count - 1)) % count
            else current
        val quote = Repository.quote(ctx, index)
        preferences.edit().putInt(K_INDEX, index).putInt(K_DAY, today()).apply()
        return quote
    }
}
