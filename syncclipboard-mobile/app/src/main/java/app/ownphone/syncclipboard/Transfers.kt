package app.ownphone.syncclipboard

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.Base64
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SyncApplication : Application() {
    internal val transfers by lazy { Transfers(this) }
}

internal sealed interface Source {
    data class Text(val value: String) : Source
    data class Document(val uri: Uri, val mime: String?) : Source
    data object Multiple : Source
    data object Unsupported : Source
}

internal enum class Direction(val label: String) { UP("上传"), DOWN("下载") }

internal data class Entry(
    val id: String,
    val kind: Kind,
    val name: String,
    val mime: String,
    val preview: String,
    val file: File,
    val time: Long,
    val direction: Direction,
    val favorite: Boolean,
)

internal data class TransferResult(val profile: Profile, val entry: Entry?, val historyWarning: String? = null)

internal class Transfers(private val context: Context) {
    val settings = Settings(context)
    private val history = History(context)
    private val resolver get() = context.contentResolver

    fun refresh(connection: Connection): Profile = SyncClient(connection).current()

    @Synchronized
    fun upload(connection: Connection, source: Source): TransferResult = withStage { stage ->
        val (profile, name, mime) = when (source) {
            is Source.Text -> {
                if (source.value.isEmpty()) throw SyncFailure("手机剪贴板为空")
                val profile = Profile.text(source.value)
                stage.writeText(source.value)
                Triple(profile, "剪贴板文本.txt", "text/plain")
            }
            is Source.Document -> {
                if (source.uri.scheme != "content") throw SyncFailure("不能读取这个文件来源")
                val mime = resolver.getType(source.uri)?.takeUnless { '*' in it } ?: source.mime
                val display = resolver.query(source.uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                val name = display?.takeIf { it.isNotBlank() } ?: generatedName(mime)
                checkName(name)
                val kind = if (mime?.startsWith("image/") == true || mimeFor(name).startsWith("image/")) Kind.IMAGE else Kind.FILE
                resolver.openInputStream(source.uri)?.use { input -> stage.outputStream().use { input.copyTo(it) } }
                    ?: throw SyncFailure("无法读取所选文件，请重新选择")
                Triple(Profile.attachment(kind, name, stage), name, mime ?: mimeFor(name))
            }
            Source.Multiple -> throw SyncFailure("首版不支持多文件组，请逐个发送")
            Source.Unsupported -> throw SyncFailure("只支持文本、图片和单文件")
        }
        SyncClient(connection).push(profile, stage)
        try {
            TransferResult(profile, history.add(profile.kind, name, mime, stage, Direction.UP))
        } catch (e: Exception) {
            Log.w("SyncClipboard", "上传成功，但本机历史写入失败：${e.javaClass.simpleName}")
            TransferResult(profile, null, "已上传，但未能保存本机历史")
        }
    }

    @Synchronized
    fun download(connection: Connection): TransferResult = withStage { stage ->
        val client = SyncClient(connection)
        val profile = client.current()
        client.fetch(profile, stage)
        val name = if (profile.kind == Kind.TEXT) "剪贴板文本.txt" else requireNotNull(profile.dataName)
        val mime = if (profile.kind == Kind.TEXT) "text/plain" else mimeFor(name).let {
            if (profile.kind == Kind.IMAGE && !it.startsWith("image/")) "image/*" else it
        }
        TransferResult(profile, history.add(profile.kind, name, mime, stage, Direction.DOWN))
    }

    fun search(query: String) = history.search(query.trim())
    fun favorite(entry: Entry) = history.favorite(entry)
    fun delete(entry: Entry) = history.delete(entry)

    private inline fun <T> withStage(block: (File) -> T): T {
        val stage = File.createTempFile("transfer-", ".part", context.cacheDir)
        return try { block(stage) } finally { stage.delete() }
    }

    private fun mimeFor(name: String): String = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT)) ?: "application/octet-stream"

    private fun generatedName(mime: String?): String {
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
        return "文件-${UUID.randomUUID()}" + if (extension.isEmpty()) "" else ".$extension"
    }
}

internal class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val address: String get() = prefs.getString("address", "").orEmpty()

    fun load(): Connection? {
        val address = address.ifEmpty { return null }
        try {
            val data = Base64.getDecoder().decode(prefs.getString("credentials", null))
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
            cipher.updateAAD(address.toByteArray())
            val credentials = JSONObject(cipher.doFinal(data.copyOfRange(12, data.size)).toString(Charsets.UTF_8))
            return Connection.parse(address, credentials.getString("username"), credentials.getString("password"))
        } catch (e: Exception) {
            throw SyncFailure("无法解锁服务器凭证，请在设置中重新输入并保存", e)
        }
    }

    fun save(connection: Connection) {
        try {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(connection.address.toByteArray())
            val value = JSONObject().put("username", connection.username).put("password", connection.password)
            val bytes = cipher.iv + cipher.doFinal(value.toString().toByteArray())
            // 需要确认实际落盘结果，不能用不返回保存状态的 edit/apply 扩展。
            if (!prefs.edit().putString("address", connection.address)
                    .putString("credentials", Base64.getEncoder().encodeToString(bytes)).commit()
            ) throw SyncFailure("未能保存服务器配置")
        } catch (e: Exception) {
            throw SyncFailure("未能保存服务器配置", e)
        }
    }

    private fun key(): SecretKey = synchronized(Settings::class.java) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(KEY, null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build())
            }.generateKey()
    }

    private companion object {
        const val KEY = "SyncClipboardConnection"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}

private class History(context: Context) : SQLiteOpenHelper(context, "transfers.db", null, 1) {
    private val root = File(context.filesDir, "transfers")

    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        """CREATE TABLE transfers (
            id TEXT PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL,
            preview TEXT NOT NULL, time INTEGER NOT NULL, direction TEXT NOT NULL, favorite INTEGER NOT NULL
        )""".trimIndent()
    )

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("未定义历史数据库升级：$oldVersion -> $newVersion")
    }

    fun add(kind: Kind, name: String, mime: String, stage: File, direction: Direction): Entry {
        checkName(name)
        val id = UUID.randomUUID().toString()
        val folder = File(root, id)
        val file = File(folder, name)
        val preview = if (kind == Kind.TEXT) stage.bufferedReader().use { reader ->
            val chars = CharArray(1200)
            val count = reader.read(chars)
            if (count > 0) String(chars, 0, count) else ""
        } else name
        val time = System.currentTimeMillis()
        try {
            if (!folder.mkdirs()) throw SyncFailure("无法创建本机历史目录")
            // 缓存与文件目录位于同一应用数据分区；先完成文件，再让它出现在历史中。
            if (!stage.renameTo(file)) throw SyncFailure("无法保存传输文件到手机")
            writableDatabase.insertOrThrow("transfers", null, ContentValues().apply {
                put("id", id); put("kind", kind.name); put("name", name); put("mime", mime)
                put("preview", preview); put("time", time); put("direction", direction.name); put("favorite", 0)
            })
        } catch (e: Exception) {
            if (!folder.deleteRecursively()) Log.w("SyncClipboard", "未能清理未写入历史的文件")
            throw e
        }
        return Entry(id, kind, name, mime, preview, file, time, direction, false)
    }

    fun search(query: String): List<Entry> {
        val entries = readableDatabase.rawQuery(
            "SELECT id,kind,name,mime,preview,time,direction,favorite FROM transfers ORDER BY time DESC, rowid DESC", null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val name = cursor.getString(2)
                    add(Entry(id, Kind.valueOf(cursor.getString(1)), name, cursor.getString(3),
                        cursor.getString(4), File(File(root, id), name), cursor.getLong(5),
                        Direction.valueOf(cursor.getString(6)), cursor.getInt(7) != 0))
                }
            }
        }
        if (query.isEmpty()) return entries
        return entries.filter { entry ->
            entry.preview.contains(query, ignoreCase = true) || entry.name.contains(query, ignoreCase = true) ||
                (entry.kind == Kind.TEXT && entry.file.isFile && entry.file.bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    var overlap = ""
                    var found = false
                    var count = reader.read(buffer)
                    while (count != -1 && !found) {
                        val segment = overlap + String(buffer, 0, count)
                        found = segment.contains(query, ignoreCase = true)
                        if (!found) {
                            overlap = segment.takeLast(query.length - 1)
                            count = reader.read(buffer)
                        }
                    }
                    found
                })
        }
    }

    fun favorite(entry: Entry) {
        writableDatabase.update("transfers", ContentValues().apply { put("favorite", if (entry.favorite) 0 else 1) },
            "id = ?", arrayOf(entry.id))
    }

    fun delete(entry: Entry) {
        writableDatabase.delete("transfers", "id = ?", arrayOf(entry.id))
        if (!File(root, entry.id).deleteRecursively()) throw SyncFailure("历史已移除，但未能清理本机文件")
    }
}
