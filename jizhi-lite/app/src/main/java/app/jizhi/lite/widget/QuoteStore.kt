package app.jizhi.lite.widget

import android.content.Context
import app.jizhi.lite.data.Quote
import app.jizhi.lite.data.Repository
import java.util.concurrent.ThreadLocalRandom

/** 每日本句 + 点击换句。 */
object QuoteStore {

    private const val PREF = "widget"
    private const val K_INDEX = "quote_index"
    private const val K_DAY = "quote_day"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun today(): Int {
        val c = java.util.Calendar.getInstance()
        return c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
    }

    fun current(ctx: Context): Quote {
        Repository.ensure(ctx)
        val p = prefs(ctx)
        val day = today()
        var idx = p.getInt(K_INDEX, -1)
        if (idx < 0 || p.getInt(K_DAY, -1) != day) {
            idx = stableIndex(day)
            p.edit().putInt(K_INDEX, idx).putInt(K_DAY, day).apply()
        }
        return Repository.quotes[idx % Repository.quotes.size]
    }

    fun next(ctx: Context): Quote {
        Repository.ensure(ctx)
        val list = Repository.quotes
        val p = prefs(ctx)
        var idx = p.getInt(K_INDEX, 0)
        if (list.size > 1) {
            var n = idx
            while (n == idx) n = ThreadLocalRandom.current().nextInt(list.size)
            idx = n
        }
        p.edit().putInt(K_INDEX, idx).putInt(K_DAY, today()).apply()
        return list[idx]
    }

    private fun stableIndex(day: Int): Int {
        val size = Repository.quotes.size
        if (size == 0) return 0
        return Math.floorMod(day, size)
    }
}
