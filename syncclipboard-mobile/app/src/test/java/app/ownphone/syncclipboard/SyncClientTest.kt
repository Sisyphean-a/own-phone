package app.ownphone.syncclipboard

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SyncClientTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun `拒绝重定向 不向别的主机发送凭证`() {
        MockWebServer().use { sink ->
            sink.enqueue(MockResponse())
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", sink.url("/capture")))
                val failure = assertThrows(SyncFailure::class.java) { client(server.port).current() }
                assertTrue(failure.message.orEmpty().contains("302"))
                assertEquals(0, sink.requestCount)
            }
        }
    }

    @Test fun `压缩包是普通文件 而文件组不会下载 未通过校验的文件不算下载成功`() {
        val transfer = temporary.newFile("照片.zip").apply { writeText("expected") }
        val profile = Profile.attachment(Kind.FILE, transfer.name, transfer)
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("tampered"))
            val destination = temporary.newFile()
            val client = client(server.port)
            val failure = assertThrows(SyncFailure::class.java) { client.fetch(profile.copy(kind = Kind.GROUP), destination) }
            assertTrue(failure.message.orEmpty().contains("文件组"))
            assertEquals(0, server.requestCount)
            assertEquals(0L, destination.length())
            assertTrue(assertThrows(SyncFailure::class.java) { client.fetch(profile, destination) }
                .message.orEmpty().contains("校验未通过"))
            assertEquals("/api/history/File-${profile.hash}/data", server.takeRequest().path)
        }
    }

    @Test fun `长文本切分使用 UTF16 且不截断代理对`() {
        val boundary = "甲".repeat(TEXT_INLINE_LIMIT - 1)
        assertNull(Profile.text(boundary + "乙").dataName)
        val profile = Profile.text(boundary + "😀")
        assertEquals(boundary, profile.text)
        assertEquals(10_241L, profile.size)
        assertTrue(profile.dataName.orEmpty().endsWith(".txt"))
        assertEquals(profile.hash, profile.dataHash)
    }

    @Test fun `真实 Rust 服务的文本 图片和单文件互传`() {
        val configuredPort = System.getenv("SYNC_TEST_PORT")
        assumeTrue("未启动隔离的本机 Rust 测试实例", !configuredPort.isNullOrEmpty())
        val port = requireNotNull(configuredPort).toInt()
        val client = client(port)
        assertTrue("服务必须使用空白临时数据目录", client.current().empty)
        val invalid = SyncClient(Connection.parse("http://127.0.0.1:$port", USER, "wrong"))
        assertTrue(assertThrows(SyncFailure::class.java, invalid::current).message.orEmpty().contains("401"))
        val short = temporary.newFile().apply { writeText("手机 ↔ 电脑") }
        val long = temporary.newFile().apply { writeText("甲".repeat(10_239) + "😀结尾") }
        val image = temporary.newFile("分享图 #1.png").apply {
            writeBytes(java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jP7sAAAAASUVORK5CYII="))
        }
        val document = temporary.newFile("普通 压缩包.zip").apply {
            java.util.zip.ZipOutputStream(outputStream()).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("hello.txt"))
                zip.write("hello".toByteArray())
                zip.closeEntry()
            }
        }
        val cases = listOf(short to Profile.text(short.readText()), long to Profile.text(long.readText()),
            image to Profile.attachment(Kind.IMAGE, image.name, image),
            document to Profile.attachment(Kind.FILE, document.name, document))
        for ((original, profile) in cases) {
            client.push(profile, original)
            val remote = client.current()
            assertEquals(profile.kind, remote.kind)
            assertEquals(profile.hash, remote.hash)
            val downloaded = temporary.newFile()
            client.fetch(remote, downloaded)
            assertArrayEquals(original.readBytes(), downloaded.readBytes())
        }
    }

    private fun client(port: Int) = SyncClient(Connection.parse("http://127.0.0.1:$port", USER, PASSWORD))

    private companion object {
        const val USER = "mobile-test"
        const val PASSWORD = "only-for-loopback-tests"
    }
}
