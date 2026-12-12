package app.ownphone.syncclipboard

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat

abstract class SyncActivity : ComponentActivity() {
    internal val model by viewModels<SyncViewModel>()
    private val saveResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val pending = model.pendingSave
        model.pendingSave = null
        if (result.resultCode == RESULT_OK && pending != null) {
            result.data?.data?.let { model.save(pending, it) } ?: model.show("未取得保存位置", true)
        }
    }

    internal fun saveFile(entry: Entry) {
        model.pendingSave = entry
        try {
            saveResult.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = entry.mime
                putExtra(Intent.EXTRA_TITLE, entry.name)
            })
        } catch (_: ActivityNotFoundException) {
            model.pendingSave = null
            model.show("系统没有可用的文件保存界面", true)
        }
    }

    internal fun openFile(entry: Entry) {
        try {
            val uri = model.getUri(entry)
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, entry.mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: ActivityNotFoundException) {
            model.show("没有能打开此文件的应用，可以先保存", true)
        } catch (e: SyncFailure) {
            model.show(e.message ?: "无法打开此文件", true)
        }
    }

    internal fun readClipboard(): Source? {
        val manager = getSystemService(ClipboardManager::class.java)
        val clip = try { manager.primaryClip } catch (_: SecurityException) { return Source.Unsupported } ?: return null
        if (clip.itemCount > 1) return Source.Multiple
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        val mime = (0 until clip.description.mimeTypeCount).map(clip.description::getMimeType)
            .firstOrNull { it.startsWith("image/") }
        val uri = item.uri
        return when {
            uri != null && mime != null -> Source.Document(uri, mime)
            item.text != null -> Source.Text(item.text.toString())
            uri != null -> Source.Document(uri, null)
            else -> Source.Unsupported
        }
    }
}

class MainActivity : SyncActivity() {
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (hasWindowFocus()) model.updateLocal(readClipboard())
    }
    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.upload(Source.Document(uri, "image/*"))
    }
    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.upload(Source.Document(uri, null))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SyncTheme {
                MainScreen(model,
                    uploadClipboard = { model.updateLocal(readClipboard()); model.upload(model.local) },
                    downloadClipboard = { model.download(::hasWindowFocus) },
                    pickImage = { imagePicker.launch("image/*") },
                    pickFile = { filePicker.launch(arrayOf("*/*")) },
                    addTile = if (Build.VERSION.SDK_INT >= 33) ::requestTile else null,
                    save = ::saveFile, open = ::openFile)
            }
        }
    }

    @androidx.annotation.RequiresApi(33)
    private fun requestTile(direction: Direction) {
        val tile = if (direction == Direction.UP) UploadTileService::class.java else DownloadTileService::class.java
        val label = getString(if (direction == Direction.UP) R.string.upload_tile else R.string.download_tile)
        val icon = if (direction == Direction.UP) R.drawable.ic_upload else R.drawable.ic_download
        val statusBar = getSystemService(StatusBarManager::class.java)
        statusBar.requestAddTileService(ComponentName(this, tile), label, Icon.createWithResource(this, icon), mainExecutor) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> model.show("已添加「$label」")
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> model.show("「$label」已在快捷设置中")
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Unit
                StatusBarManager.TILE_ADD_REQUEST_ERROR_REQUEST_IN_PROGRESS -> model.show("请先完成当前的添加请求")
                else -> model.show("未能添加「$label」，可在下拉快捷设置中手动添加", true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipboardListener)
        model.reloadHistory()
    }

    override fun onPause() {
        getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipboardListener)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) model.updateLocal(readClipboard())
    }
}

abstract class ShortcutActivity : SyncActivity() {
    internal abstract val direction: Direction

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SyncTheme {
                ShortcutScreen(model, direction, ::saveFile, ::openFile, ::finish) {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
            }
        }
    }
}

class TileActivity : ShortcutActivity() {
    override val direction get() = if (intent.action == TILE_DOWNLOAD) Direction.DOWN else Direction.UP

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) model.startShortcut {
            if (direction == Direction.DOWN) model.download(::hasWindowFocus)
            else model.upload(readClipboard())
        }
    }
}

class ShareActivity : ShortcutActivity() {
    override val direction = Direction.UP

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        model.startShortcut {
            val source = try { sharedSource(intent) } catch (_: RuntimeException) { Source.Unsupported }
            model.upload(source)
        }
    }

    // 只提取普通文本或经过授权检查的 URI，不转发从分享方接收的 Intent。
    @SuppressLint("UnsafeIntentLaunch")
    private fun sharedSource(intent: Intent): Source {
        if ((intent.clipData?.itemCount ?: 0) > 1) return Source.Multiple
        val item = intent.clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: item?.uri
            Intent.ACTION_SEND_MULTIPLE -> {
                val entries = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if ((entries?.size ?: 0) > 1) return Source.Multiple
                entries?.singleOrNull() ?: item?.uri ?: return Source.Unsupported
            }
            else -> return Source.Unsupported
        }
        if (uri != null) {
            // 导出的分享入口只读取对方明确授权的内容，不接收私有文件路径或本应用历史 URI。
            if (uri.scheme != "content" || uri.authority == "$packageName.files" ||
                intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0 ||
                checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    != PackageManager.PERMISSION_GRANTED
            ) return Source.Unsupported
            return Source.Document(uri, intent.type?.takeUnless { '*' in it })
        }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: item?.text
        return text?.let { Source.Text(it.toString()) } ?: Source.Unsupported
    }
}

private const val TILE_UPLOAD = "app.ownphone.syncclipboard.TILE_UPLOAD"
private const val TILE_DOWNLOAD = "app.ownphone.syncclipboard.TILE_DOWNLOAD"

abstract class ClipboardTile : TileService() {
    protected abstract val action: String

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { launchClipboard() } else launchClipboard()
    }

    // Android 13 及以下没有接收 PendingIntent 的重载。
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchClipboard() {
        val intent = Intent(this, TileActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else startActivityAndCollapse(intent)
    }
}

class UploadTileService : ClipboardTile() { override val action = TILE_UPLOAD }
class DownloadTileService : ClipboardTile() { override val action = TILE_DOWNLOAD }
