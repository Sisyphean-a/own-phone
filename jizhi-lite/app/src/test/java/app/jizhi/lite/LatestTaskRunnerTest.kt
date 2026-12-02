package app.jizhi.lite

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestTaskRunnerTest {
    @Test
    fun oldCompletionCannotOverwriteNewQueryOrTab() {
        val deliveries = LinkedBlockingQueue<() -> Unit>()
        val values = mutableListOf<String>()
        LatestTaskRunner { deliveries.add(it) }.use { runner ->
            runner.submit(task = { "篇目旧查询" }) { values.add(it.getOrThrow()) }
            val old = deliveries.poll(3, TimeUnit.SECONDS)
            assertNotNull(old)
            runner.submit(task = { "作者新查询" }) { values.add(it.getOrThrow()) }
            val latest = deliveries.poll(3, TimeUnit.SECONDS)
            assertNotNull(latest)
            old!!()
            latest!!()
            assertEquals(listOf("作者新查询"), values)
        }
    }

    @Test
    fun newRequestInterruptsRunningWork() {
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val deliveries = LinkedBlockingQueue<() -> Unit>()
        val values = mutableListOf<String>()
        LatestTaskRunner { deliveries.add(it) }.use { runner ->
            runner.submit(task = {
                started.countDown()
                try {
                    CountDownLatch(1).await()
                    "旧查询"
                } catch (error: InterruptedException) {
                    interrupted.countDown()
                    throw error
                }
            }) { values.add(it.getOrThrow()) }
            assertTrue(started.await(3, TimeUnit.SECONDS))
            runner.submit(task = { "新查询" }) { values.add(it.getOrThrow()) }
            assertTrue(interrupted.await(3, TimeUnit.SECONDS))
            val latest = deliveries.poll(3, TimeUnit.SECONDS)
            assertNotNull(latest)
            latest!!()
            assertEquals(listOf("新查询"), values)
            assertTrue(deliveries.isEmpty())
        }
    }

    @Test
    fun closingPageDiscardsAlreadyPostedCompletion() {
        val deliveries = LinkedBlockingQueue<() -> Unit>()
        val values = mutableListOf<String>()
        val runner = LatestTaskRunner { deliveries.add(it) }
        try {
            runner.submit(task = { "详情" }) { values.add(it.getOrThrow()) }
            val delivered = deliveries.poll(3, TimeUnit.SECONDS)
            assertNotNull(delivered)
            runner.close()
            delivered!!()
            assertTrue(values.isEmpty())
        } finally {
            runner.close()
        }
    }

    @Test
    fun queryFailureIsDeliveredInsteadOfBecomingEmptySuccess() {
        val deliveries = LinkedBlockingQueue<() -> Unit>()
        val failure = IllegalStateException("读取失败")
        var observed: Throwable? = null
        LatestTaskRunner { deliveries.add(it) }.use { runner ->
            runner.submit<String>(task = { throw failure }) { observed = it.exceptionOrNull() }
            val delivered = deliveries.poll(3, TimeUnit.SECONDS)
            assertNotNull(delivered)
            delivered!!()
            assertEquals(failure, observed)
        }
    }
}
