package app.ownphone.syncclipboard

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class Notice(val message: String, val error: Boolean = false)

internal class SyncViewModel(private val application: Application) : AndroidViewModel(application) {
    private val transfers get() = (application as SyncApplication).transfers
    private var searchJob: Job? = null
    private var startedShortcut = false
    var busy by mutableStateOf(false)
        private set
    var remote by mutableStateOf<Profile?>(null)
        private set
    var local by mutableStateOf<Source?>(null)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set
    var currentServer by mutableStateOf("")
        private set
    var address by mutableStateOf("")
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var entries by mutableStateOf(emptyList<Entry>())
        private set
    var search by mutableStateOf("")
        private set
    var selected by mutableStateOf<Entry?>(null)
    var pendingSave: Entry? = null
    var showFavorites by mutableStateOf(false)

    init {
        currentServer = transfers.settings.address
        address = currentServer
        viewModelScope.launch {
            try {
                val saved = io { transfers.settings.load() }
                if (saved != null && address == saved.address && username.isEmpty() && password.isEmpty()) {
                    username = saved.username
                    password = saved.password
                }
            } catch (e: Exception) {
                fail(e, "读取服务器配置失败")
            }
        }
    }

    fun updateLocal(source: Source?) { local = source }
    fun dismiss() { notice = null }
    fun show(message: String, error: Boolean = false) { notice = Notice(message, error) }

    fun checkConnection() = runAction("连接测试失败") {
        val connection = Connection.parse(address, username, password)
        io { transfers.refresh(connection) }
        show("连接成功，尚未保存配置")
    }

    fun saveConnection() = runAction("保存服务器失败") {
        val connection = Connection.parse(address, username, password)
        io { transfers.settings.save(connection) }
        address = connection.address
        currentServer = connection.address
        remote = null
        show("服务器配置已保存")
    }

    fun refresh() = runAction("读取远端剪贴板失败") {
        remote = null
        remote = io { transfers.refresh(configured()) }
    }

    fun upload(source: Source?) {
        when (source) {
            null -> show("手机剪贴板为空", true)
            Source.Multiple -> show("首版不支持多文件组，请逐个发送", true)
            Source.Unsupported -> show("只支持可读取的文本、图片和单文件", true)
            else -> runAction("上传失败，请重试") {
                val result = io { transfers.upload(configured(), source) }
                remote = result.profile
                if (result.historyWarning != null) show(result.historyWarning, true) else show("上传成功")
                reloadHistory()
            }
        }
    }

    fun download(hasFocus: () -> Boolean) = runAction("下载失败，请重试") {
        val result = io { transfers.download(configured()) }
        val entry = requireNotNull(result.entry)
        remote = result.profile
        selected = entry
        reloadHistory()
        if (entry.kind != Kind.TEXT) {
            show("下载成功")
        } else {
            // 手动拉取完成后仅在当前窗口仍有焦点时回贴，避免切到其他应用后覆盖剪贴板。
            try {
                val clip = if (hasFocus()) createClip(entry) else null
                if (clip != null && hasFocus()) {
                    writeClipboard(clip)
                    show("已下载并复制到剪贴板")
                } else {
                    show("已下载，回到本页可复制")
                }
            } catch (e: Exception) {
                fail(e, "无法复制到剪贴板") { reason -> "已下载，$reason" }
            }
        }
    }

    fun startShortcut(action: () -> Unit) {
        if (startedShortcut) return
        startedShortcut = true
        action()
    }

    fun setQuery(value: String) {
        search = value
        reloadHistory(debounce = true)
    }

    fun reloadHistory(debounce: Boolean = false) {
        searchJob?.cancel()
        val query = search
        searchJob = viewModelScope.launch {
            if (debounce) delay(180)
            try {
                entries = io { transfers.search(query) }
            } catch (e: Exception) {
                fail(e, "无法读取本机历史")
            }
        }
    }

    fun favorite(entry: Entry) = runAction("未能修改收藏") {
        io { transfers.favorite(entry) }
        if (selected?.id == entry.id) selected = entry.copy(favorite = !entry.favorite)
        reloadHistory()
    }

    fun delete(entry: Entry) = runAction("未能删除本机记录") {
        try {
            io { transfers.delete(entry) }
            show("已删除本机记录")
        } finally {
            selected = null
            reloadHistory()
        }
    }

    fun copy(entry: Entry) = runAction("无法复制到剪贴板，可尝试保存文件") {
        writeClipboard(createClip(entry))
        show("已复制到手机剪贴板")
    }

    private suspend fun createClip(entry: Entry): ClipData = when (entry.kind) {
        Kind.TEXT -> ClipData.newPlainText("SyncClipboard", io { readClipboardText(entry) })
        Kind.IMAGE -> ClipData(entry.name, arrayOf(entry.mime), ClipData.Item(getUri(entry)))
        else -> throw SyncFailure("文件可以保存或打开，不复制到剪贴板")
    }

    private fun writeClipboard(clip: ClipData) {
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        application.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    fun getUri(entry: Entry): Uri {
        if (!entry.file.isFile) throw SyncFailure("本机历史附件已不存在")
        return FileProvider.getUriForFile(application, "${application.packageName}.files", entry.file)
    }

    fun save(entry: Entry, target: Uri) = runAction("未能保存到所选位置") {
        io {
            val output = application.contentResolver.openOutputStream(target, "wt")
                ?: throw SyncFailure("无法打开所选保存位置")
            output.use { stream -> entry.file.inputStream().use { it.copyTo(stream) } }
        }
        show("已保存到所选位置")
    }

    private fun readClipboardText(entry: Entry): String = entry.file.bufferedReader().use { reader ->
        buildString {
            val buffer = CharArray(8192)
            var read = reader.read(buffer)
            while (read != -1) {
                // 文本跨 Binder 使用 UTF-16；为系统的共享事务缓冲区留出封包和并发空间。
                if (length + read > 256 * 1024) throw SyncFailure("文本太长，无法复制到系统剪贴板，请保存为文件")
                append(buffer, 0, read)
                read = reader.read(buffer)
            }
        }
    }

    private fun configured() = transfers.settings.load() ?: throw SyncFailure("请先在设置中保存服务器地址和凭证")

    private fun runAction(failure: String, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        viewModelScope.launch {
            try {
                operation()
            } catch (e: Exception) {
                fail(e, failure)
            } finally {
                busy = false
            }
        }
    }

    private fun fail(e: Exception, fallback: String, message: (String) -> String = { it }) {
        if (e is CancellationException) throw e
        Log.w("SyncClipboard", "$fallback：${e.javaClass.simpleName}")
        val reason = if (e is SyncFailure) e.message ?: fallback else fallback
        show(message(reason), true)
    }

    private suspend fun <T> io(action: () -> T): T = withContext(Dispatchers.IO) { action() }
}
