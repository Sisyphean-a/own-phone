package app.jizhi.lite.ui

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * 从 assets/fonts/ming.otf 加载汇文明朝体。
 * 自定义字体放在 assets 而不是 res/font，是为了能按覆盖档位动态裁剪体积。
 */
class MingTextView @JvmOverloads constructor(
    ctx: Context, attrs: AttributeSet? = null, defStyle: Int = android.R.attr.textViewStyle
) : AppCompatTextView(ctx, attrs, defStyle) {

    init { apply() }

    private fun apply() {
        try {
            typeface = Typefaces.ming(context)
        } catch (e: Throwable) {
            // 保留系统字体
        }
    }
}

object Typefaces {
    @Volatile private var cached: android.graphics.Typeface? = null

    @Synchronized
    fun ming(ctx: Context): android.graphics.Typeface {
        cached?.let { return it }
        val t = try {
            android.graphics.Typeface.createFromAsset(ctx.applicationContext.assets, "fonts/ming.otf")
        } catch (e: Throwable) {
            android.graphics.Typeface.SERIF
        }
        cached = t
        return t
    }
}
