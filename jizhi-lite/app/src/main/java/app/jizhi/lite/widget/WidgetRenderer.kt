package app.jizhi.lite.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.jizhi.lite.data.Quote
import kotlin.math.max

/**
 * 把文字画成 Bitmap 再塞进 RemoteViews。
 * 这是原生桌面小组件使用自定义字体的唯一可靠方式——RemoteViews 里的 TextView 不能加载 assets 字体。
 */
object WidgetRenderer {

    private var typeface: Typeface? = null

    fun face(ctx: Context): Typeface = typeface ?: run {
        val t = try {
            Typeface.createFromAsset(ctx.assets, "fonts/ming.otf")
        } catch (e: Throwable) {
            Typeface.SERIF
        }
        typeface = t
        t
    }

    /**
     * @param pxWidth 目标画布宽度（像素）。传 0 表示按单行自适应。
     */
    fun render(
        ctx: Context,
        text: String,
        spSize: Float,
        color: Int,
        align: Layout.Alignment,
        pxWidth: Int,
        lineSpacingMult: Float = 1.15f,
    ): Bitmap {
        val density = ctx.resources.displayMetrics.scaledDensity
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = face(ctx)
            textSize = spSize * density
            this.color = color
        }
        val width = if (pxWidth > 0) pxWidth else {
            val m = paint.measureText(text)
            max(1, m.toInt() + 8)
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .build()
        val w = max(1, layout.width)
        val h = max(1, layout.height)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        layout.draw(Canvas(bmp))
        return bmp
    }

    fun transparent(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

    const val COLOR_LIGHT = Color.WHITE
    val COLOR_DARK: Int = Color.parseColor("#FF1A1A1A")
}
