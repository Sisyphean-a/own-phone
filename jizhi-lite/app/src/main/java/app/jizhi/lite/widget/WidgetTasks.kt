package app.jizhi.lite.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import java.util.concurrent.Executors

/** 小组件读取和绘制串行执行，广播在后台工作完成后结束。 */
object WidgetTasks {
    private val executor = Executors.newSingleThreadExecutor()

    fun execute(
        ctx: Context,
        pending: BroadcastReceiver.PendingResult? = null,
        completed: (Result<Unit>) -> Unit = {},
        action: (Context) -> Unit,
    ) {
        val app = ctx.applicationContext
        executor.execute {
            try {
                val result = try {
                    action(app)
                    Result.success(Unit)
                } catch (error: Exception) {
                    Log.e("Jizhi", "小组件更新失败", error)
                    Result.failure(error)
                }
                completed(result)
            } finally {
                pending?.finish()
            }
        }
    }
}
