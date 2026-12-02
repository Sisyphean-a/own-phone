package app.jizhi.lite

import java.io.Closeable
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** 合并等待中的请求，中断过期计算，并在交付时再次核验代次；由页面生命周期关闭。 */
class LatestTaskRunner(private val deliver: (() -> Unit) -> Unit) : Closeable {
    private val executor = ScheduledThreadPoolExecutor(1).apply {
        removeOnCancelPolicy = true
        executeExistingDelayedTasksAfterShutdownPolicy = false
    }
    private var pending: ScheduledFuture<*>? = null
    private var generation = 0L
    private var closed = false

    @Synchronized
    fun <T> submit(delayMillis: Long = 0, task: () -> T, completed: (Result<T>) -> Unit) {
        check(!closed) { "页面任务已关闭" }
        pending?.cancel(true)
        val request = ++generation
        pending = executor.schedule({
            val result = try {
                Result.success(task())
            } catch (_: InterruptedException) {
                return@schedule
            } catch (error: Exception) {
                Result.failure(error)
            }
            if (Thread.currentThread().isInterrupted) return@schedule
            deliver {
                synchronized(this) {
                    if (!closed && request == generation) completed(result)
                }
            }
        }, delayMillis, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    override fun close() {
        closed = true
        generation++
        pending?.cancel(true)
        executor.shutdownNow()
    }
}
