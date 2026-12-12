package app.ownphone.syncclipboard

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SyncTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF9BCDEB), secondary = Color(0xFFAFCAD9), surface = Color(0xFF10191F),
    ) else lightColorScheme(
        primary = Color(0xFF245D7A), secondary = Color(0xFF406272), surface = Color(0xFFF5FAFD),
    )
    MaterialTheme(colorScheme = colors, content = content)
}

private enum class Page(val title: String, val icon: Int) {
    HOME("剪贴板", R.drawable.ic_tab_clipboard),
    HISTORY("历史", R.drawable.ic_tab_history),
    SETTINGS("设置", R.drawable.ic_tab_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
    model: SyncViewModel,
    uploadClipboard: () -> Unit,
    downloadClipboard: () -> Unit,
    pickImage: () -> Unit,
    pickFile: () -> Unit,
    addTile: ((Direction) -> Unit)?,
    save: (Entry) -> Unit,
    open: (Entry) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    val entry = model.selected
    BackHandler(entry != null) { model.selected = null }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(if (entry == null) "SyncClipboard" else "传输详情",
                    modifier = Modifier.semantics { heading() }, fontWeight = FontWeight.Bold)
            },
            navigationIcon = {
                if (entry != null) TextButton(onClick = { model.selected = null }) { Text("返回") }
            },
        )
    }, bottomBar = {
        if (entry == null) NavigationBar {
            Page.entries.forEach { tab ->
                NavigationBarItem(selected = tab == page, onClick = {
                    if (tab != page) model.dismiss()
                    page = tab
                    if (tab == Page.HISTORY) model.reloadHistory()
                }, icon = {
                    Icon(painterResource(tab.icon), contentDescription = null, modifier = Modifier.size(24.dp))
                }, label = { Text(tab.title) })
            }
        }
    }) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            Status(model)
            if (entry != null) {
                Detail(entry, model.busy, { model.copy(entry) }, { save(entry) }, { open(entry) })
            } else when (page) {
                Page.HOME -> Home(model, uploadClipboard, downloadClipboard, pickImage, pickFile) { page = Page.SETTINGS }
                Page.HISTORY -> HistoryScreen(model)
                Page.SETTINGS -> SettingsScreen(model, addTile)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortcutScreen(
    model: SyncViewModel,
    direction: Direction,
    save: (Entry) -> Unit,
    open: (Entry) -> Unit,
    close: () -> Unit,
    openApp: () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("${direction.label}剪贴板") }, actions = {
            TextButton(onClick = close) { Text("关闭") }
        })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Status(model)
            val entry = model.selected
            if (entry != null) {
                Detail(entry, model.busy, { model.copy(entry) }, { save(entry) }, { open(entry) })
            } else {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (model.busy) Text("正在${direction.label}…")
                    if (!model.busy && model.currentServer.isEmpty()) Button(onClick = openApp) { Text("打开 SyncClipboard 配置") }
                }
            }
        }
    }
}

@Composable
private fun Status(model: SyncViewModel) {
    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    model.notice?.let { notice ->
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            shape = MaterialTheme.shapes.medium,
            color = if (notice.error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (notice.error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(notice.message, Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = model::dismiss) { Text("关闭") }
            }
        }
    }
}

@Composable
private fun Home(
    model: SyncViewModel,
    upload: () -> Unit,
    download: () -> Unit,
    image: () -> Unit,
    file: () -> Unit,
    settings: () -> Unit,
) {
    val ready = model.currentServer.isNotEmpty()
    val enabled = ready && !model.busy
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!ready) Panel("未配置服务器") {
            Button(onClick = settings) { Text("去设置") }
        }
        Panel("本机剪贴板", when (val source = model.local) {
            is Source.Text -> source.value.take(500).ifBlank { "空白文本" }
            is Source.Document -> if (source.mime?.startsWith("image/") == true) "图片" else "文件"
            Source.Multiple -> "多个项目，请逐个上传"
            Source.Unsupported -> "不支持此内容"
            null -> "无内容"
        }) {
            Button(onClick = upload, enabled = enabled && model.local != null) { Text("上传") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = image, enabled = enabled) { Text("选图片") }
                OutlinedButton(onClick = file, enabled = enabled) { Text("选文件") }
            }
        }
        val remote = model.remote
        Panel("远端剪贴板", when {
            !ready -> null
            remote == null -> "未读取"
            remote.empty -> "无内容"
            remote.kind == Kind.GROUP -> "不支持文件组"
            remote.kind == Kind.TEXT -> remote.text.take(500).ifBlank { "空白文本" }
            else -> "${remote.kind.label} · ${remote.text.ifBlank { remote.dataName.orEmpty() }}"
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = download, enabled = enabled) { Text("下载") }
                TextButton(onClick = model::refresh, enabled = enabled) { Text("刷新") }
            }
        }
    }
}

@Composable
private fun SettingsScreen(model: SyncViewModel, addTile: ((Direction) -> Unit)?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel("服务器连接") {
            val input = Modifier.fillMaxWidth()
            val cleartext = model.address.trim().startsWith("http://", ignoreCase = true)
            OutlinedTextField(model.address, { model.address = it }, input,
                enabled = !model.busy, singleLine = true, label = { Text("服务器地址") },
                supportingText = if (cleartext) ({ Text("HTTP 不加密，仅用于可信网络。", color = MaterialTheme.colorScheme.error) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(model.username, { model.username = it }, input,
                enabled = !model.busy, singleLine = true, label = { Text("用户名") })
            OutlinedTextField(model.password, { model.password = it }, input,
                enabled = !model.busy, singleLine = true, label = { Text("密码") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = model::checkConnection, enabled = !model.busy) { Text("测试连接") }
                Button(onClick = model::saveConnection, enabled = !model.busy) { Text("保存") }
            }
        }
        if (addTile == null) {
            Panel("快捷磁贴", "在快捷设置的编辑页添加「上传剪贴板」和「下载剪贴板」。") { }
        } else Panel("快捷磁贴") {
            OutlinedButton(onClick = { addTile(Direction.UP) }) { Text("添加「上传剪贴板」") }
            OutlinedButton(onClick = { addTile(Direction.DOWN) }) { Text("添加「下载剪贴板」") }
        }
    }
}

@Composable
private fun HistoryScreen(model: SyncViewModel) {
    var delete by rememberSaveable { mutableStateOf<String?>(null) }
    val candidate = model.entries.firstOrNull { it.id == delete }
    if (candidate != null) AlertDialog(
        onDismissRequest = { delete = null }, title = { Text("删除这条本机记录？") },
        text = { Text("不会删除服务器或电脑上的内容。") },
        confirmButton = { TextButton(onClick = { delete = null; model.delete(candidate) }) { Text("删除") } },
        dismissButton = { TextButton(onClick = { delete = null }) { Text("取消") } },
    )
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(model.search, model::setQuery, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("搜索文本或文件名") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!model.showFavorites, { model.showFavorites = false }, { Text("全部") })
            FilterChip(model.showFavorites, { model.showFavorites = true }, { Text("收藏") })
        }
        val entries = if (model.showFavorites) model.entries.filter { it.favorite } else model.entries
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                Text(if (model.search.isNotBlank()) "没有匹配的记录" else if (model.showFavorites) "还没有收藏" else "还没有本机传输记录",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = Entry::id) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().clickable { model.selected = entry }.padding(12.dp)) {
                        Text(entry.preview.ifBlank { "空白文本" }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        Text("${entry.direction.label} · ${entry.kind.label} · ${date(entry.time)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.padding(horizontal = 6.dp)) {
                        TextButton(onClick = { model.favorite(entry) }, enabled = !model.busy) {
                            Text(if (entry.favorite) "取消收藏" else "收藏")
                        }
                        TextButton(onClick = { delete = entry.id }, enabled = !model.busy) { Text("删除") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(entry: Entry, busy: Boolean, copy: () -> Unit, save: () -> Unit, open: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Panel("${entry.kind.label} · ${entry.direction.label}", date(entry.time)) {
            if (entry.kind == Kind.IMAGE) {
                val bitmap by produceState<ImageBitmap?>(null, entry.id) {
                    value = withContext(Dispatchers.IO) {
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(entry.file.path, options)
                        var sample = 1
                        while (maxOf(options.outWidth, options.outHeight) / sample > 1440) sample *= 2
                        BitmapFactory.decodeFile(entry.file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                    }
                }
                bitmap?.let { Image(it, entry.name, Modifier.fillMaxWidth().heightIn(max = 360.dp), contentScale = ContentScale.Fit) }
            }
            SelectionContainer {
                Text(entry.preview.ifBlank { "空白文本" }, color = MaterialTheme.colorScheme.onSurface)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.kind == Kind.TEXT || entry.kind == Kind.IMAGE) {
                    Button(onClick = copy, enabled = !busy) { Text("复制") }
                }
                OutlinedButton(onClick = save, enabled = !busy) { Text("保存") }
                if (entry.kind != Kind.TEXT) OutlinedButton(onClick = open, enabled = !busy) { Text("打开") }
            }
        }
    }
}

@Composable
private fun Panel(title: String, description: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, maxLines = 5, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

private fun date(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
