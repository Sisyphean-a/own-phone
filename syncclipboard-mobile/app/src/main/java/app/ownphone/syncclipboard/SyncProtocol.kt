package app.ownphone.syncclipboard

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import javax.net.ssl.SSLException

internal const val TEXT_INLINE_LIMIT = 10_240
private const val MAX_PROFILE_BYTES = 32 * 1024 * 1024
private val sha256Pattern = Regex("[A-Fa-f0-9]{64}")
private val hex = "0123456789ABCDEF"

internal class SyncFailure(message: String, cause: Throwable? = null) : IOException(message, cause)

internal enum class Kind(val wire: String, val label: String) {
    TEXT("Text", "文本"), IMAGE("Image", "图片"), FILE("File", "文件"), GROUP("Group", "文件组");
}

internal class Connection private constructor(val address: String, val username: String, val password: String) {
    val authHeader: String
        get() = "Basic " + Base64.getEncoder().encodeToString("$username:$password".toByteArray())

    companion object {
        fun parse(address: String, username: String, password: String): Connection {
            val input = address.trim()
            if (input.isEmpty()) throw SyncFailure("请填写服务器地址")
            val url = try { URI(input) } catch (e: Exception) { throw SyncFailure("服务器地址格式不正确", e) }
            val scheme = url.scheme?.lowercase(Locale.ROOT)
            if (scheme !in setOf("http", "https") || url.host == null || url.port > 65535 || url.port == 0 ||
                url.rawUserInfo != null || url.rawQuery != null || url.rawFragment != null
            ) throw SyncFailure("请输入以 https:// 或 http:// 开头的服务器地址，不要在地址中填写凭证")
            val user = username.trim()
            if (user.isEmpty() || ':' in user || password.isEmpty()) throw SyncFailure("请填写用户名和密码（用户名不能包含冒号）")
            val ascii = url.toASCIIString()
            return Connection(scheme + ascii.substring(ascii.indexOf(':')).trimEnd('/'), user, password)
        }
    }
}

internal data class Profile(
    val kind: Kind,
    val hash: String,
    val text: String,
    val dataName: String? = null,
    val dataHash: String? = null,
    val size: Long? = null,
) {
    val empty get() = kind == Kind.TEXT && text.isEmpty() && dataName == null

    fun json(): JSONObject = JSONObject()
        .put("type", kind.wire).put("hash", hash).put("text", text)
        .put("hasData", dataName != null).put("dataName", dataName ?: JSONObject.NULL)
        .also { if (dataHash != null) it.put("transferDataHash", dataHash) }
        .also { if (size != null) it.put("size", size) }

    companion object {
        fun parse(json: JSONObject): Profile {
            val wire = json.getString("type")
            val kind = Kind.entries.firstOrNull { it.wire == wire } ?: throw SyncFailure("不支持的远端内容类型")
            val hash = checkedHash(json.getString("hash"))
            val dataName = if (json.getBoolean("hasData")) json.getString("dataName").also(::checkName) else null
            val dataHash = json.takeUnless { it.isNull("transferDataHash") }
                ?.getString("transferDataHash")?.let(::checkedHash)
            val size = json.takeUnless { it.isNull("size") }?.getLong("size")
            return Profile(kind, hash, json.getString("text"), dataName, dataHash, size)
        }

        fun text(value: String): Profile {
            val hash = sha256(value.toByteArray())
            if (value.length <= TEXT_INLINE_LIMIT) return Profile(Kind.TEXT, hash, value, size = value.length.toLong())
            val end = if (Character.isHighSurrogate(value[TEXT_INLINE_LIMIT - 1])) TEXT_INLINE_LIMIT - 1 else TEXT_INLINE_LIMIT
            return Profile(Kind.TEXT, hash, value.substring(0, end), "Text_${hash.take(32)}.txt", hash, value.length.toLong())
        }

        fun attachment(kind: Kind, name: String, file: File): Profile {
            check(kind == Kind.IMAGE || kind == Kind.FILE)
            checkName(name)
            val dataHash = file.inputStream().use(::sha256)
            return Profile(kind, fileHash(name, dataHash), name, name, dataHash, file.length())
        }
    }
}

internal fun checkName(name: String) {
    if (name.isBlank() || name in setOf(".", "..") || name.any { it == '/' || it == '\\' || it.isISOControl() }) {
        throw SyncFailure("文件名不合法")
    }
}

internal fun fileHash(name: String, dataHash: String): String = sha256("$name|${checkedHash(dataHash)}".toByteArray())

private fun checkedHash(value: String): String {
    if (!sha256Pattern.matches(value)) throw SyncFailure("服务器返回了无效的内容校验值")
    return value.uppercase(Locale.ROOT)
}

internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).hex()

internal fun sha256(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var count = input.read(buffer)
    while (count != -1) {
        digest.update(buffer, 0, count)
        count = input.read(buffer)
    }
    return digest.digest().hex()
}

private fun ByteArray.hex() = buildString(size * 2) {
    for (byte in this@hex) {
        val value = byte.toInt() and 0xff
        append(hex[value ushr 4]); append(hex[value and 15])
    }
}

internal class SyncClient(private val connection: Connection) {
    fun current(): Profile = request("GET", "/SyncClipboard.json") { http ->
        val bytes = http.inputStream.use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val output = java.io.ByteArrayOutputStream()
            var read = input.read(buffer)
            while (read != -1) {
                if (output.size() + read > MAX_PROFILE_BYTES) throw SyncFailure("远端剪贴板描述过大")
                output.write(buffer, 0, read)
                read = input.read(buffer)
            }
            output.toByteArray()
        }
        try {
            Profile.parse(JSONObject(bytes.toString(Charsets.UTF_8)))
        } catch (e: org.json.JSONException) {
            throw SyncFailure("这个地址没有返回有效的 SyncClipboard 剪贴板", e)
        }
    }

    fun push(profile: Profile, payload: File) {
        if (profile.dataName != null) {
            val path = "/file/" + URLEncoder.encode(profile.dataName, "UTF-8").replace("+", "%20")
            request("PUT", path, "application/octet-stream", payload.length(), { http ->
                http.outputStream.use { out -> payload.inputStream().use { it.copyTo(out) } }
            }) { }
        }
        val bytes = profile.json().toString().toByteArray()
        request("PUT", "/SyncClipboard.json", "application/json; charset=utf-8", bytes.size.toLong(), { http ->
            http.outputStream.use { it.write(bytes) }
        }) { }
    }

    fun fetch(profile: Profile, destination: File) {
        if (profile.kind == Kind.GROUP) throw SyncFailure("首版暂不支持电脑发来的多文件组")
        if (profile.empty) throw SyncFailure("远端剪贴板为空")
        if (profile.dataName == null) {
            if (profile.kind != Kind.TEXT) throw SyncFailure("远端没有提供要下载的文件")
            destination.writeText(profile.text)
        } else {
            // 按当前内容的身份下载，避免不同设备上传同名文件时取错数据。
            request("GET", "/api/history/${profile.kind.wire}-${profile.hash}/data") { http ->
                http.inputStream.use { input -> destination.outputStream().use { input.copyTo(it) } }
            }
        }
        val actual = destination.inputStream().use(::sha256)
        val reconstructed = if (profile.kind == Kind.TEXT) actual else fileHash(requireNotNull(profile.dataName), actual)
        if ((profile.dataHash != null && profile.dataHash != actual) || reconstructed != profile.hash ||
            (profile.kind != Kind.TEXT && profile.size != null && destination.length() != profile.size)
        ) throw SyncFailure("下载内容校验未通过，请刷新后重试")
    }

    private fun <T> request(
        method: String,
        path: String,
        contentType: String? = null,
        length: Long = 0,
        write: ((HttpURLConnection) -> Unit)? = null,
        read: (HttpURLConnection) -> T,
    ): T {
        val http = URI(connection.address + path).toURL().openConnection() as HttpURLConnection
        try {
            // 凭证只发往设置中指定的服务器，不跟随重定向，也不放宽 TLS 校验。
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 10_000
            http.readTimeout = 30_000
            http.requestMethod = method
            http.setRequestProperty("Authorization", connection.authHeader)
            if (write != null) {
                http.doOutput = true
                http.setRequestProperty("Content-Type", contentType)
                http.setFixedLengthStreamingMode(length)
                write(http)
            }
            return when (val code = http.responseCode) {
                in 200..299 -> read(http)
                401, 403 -> throw SyncFailure("认证失败，请检查用户名和密码（HTTP $code）")
                in 300..399 -> throw SyncFailure("服务器要求跳转，请在设置中填写最终地址（HTTP $code）")
                else -> throw SyncFailure("服务器未能完成请求（HTTP $code）")
            }
        } catch (e: SyncFailure) {
            throw e
        } catch (e: SSLException) {
            throw SyncFailure("HTTPS 证书或安全连接验证失败", e)
        } catch (e: java.net.SocketTimeoutException) {
            throw SyncFailure("连接或传输超时，请重试", e)
        } catch (e: IOException) {
            throw SyncFailure("无法连接服务器或传输中断，请检查地址和网络", e)
        } finally {
            http.disconnect()
        }
    }
}
