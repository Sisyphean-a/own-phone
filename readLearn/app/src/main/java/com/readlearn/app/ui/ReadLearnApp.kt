package com.readlearn.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.readlearn.app.AppDestination
import com.readlearn.app.LearningViewModel
import com.readlearn.app.LearningUiState
import com.readlearn.app.content.AnswerOption
import com.readlearn.app.content.LearningBackground
import com.readlearn.app.content.LearningQuestion
import com.readlearn.app.content.LearningDocument

@Composable
fun ReadLearnApp(viewModel: LearningViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val currentQuestion = state.questions.firstOrNull { it.id == state.currentQuestionId }

    BackHandler(
        enabled = !state.isLoading && state.errorMessage == null && state.destination != AppDestination.HOME,
    ) {
        viewModel.navigateBack()
    }

    ReadLearnTheme {
        Scaffold(
            containerColor = ReadLearnColors.Paper,
            bottomBar = {
                if (!state.isLoading && state.errorMessage == null) {
                    ReadLearnBottomBar(
                        selected = state.destination,
                        onSelect = viewModel::navigate,
                    )
                }
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ReadLearnColors.Paper)
                    .padding(contentPadding),
            ) {
                when {
                    state.isLoading -> LoadingState()
                    state.errorMessage != null -> ErrorState(state.errorMessage ?: "题库加载失败")
                    else -> when (state.destination) {
                        AppDestination.HOME -> HomeScreen(
                            state = state,
                            onContinue = { viewModel.startPractice() },
                            onOpenLibrary = { documentId ->
                                viewModel.selectDocument(documentId)
                                viewModel.navigate(AppDestination.LIBRARY)
                            },
                        )

                        AppDestination.LIBRARY -> LibraryScreen(
                            state = state,
                            onDocumentSelected = viewModel::selectDocument,
                            onChapterSelected = { chapterId -> viewModel.startPractice(chapterId) },
                        )

                        AppDestination.PRACTICE -> PracticeScreen(
                            state = state,
                            question = currentQuestion,
                            backgrounds = state.currentQuestionId
                                ?.let { questionId -> state.questionBackgrounds[questionId] }
                                ?.mapNotNull { backgroundId -> state.backgrounds.firstOrNull { it.id == backgroundId } }
                                .orEmpty(),
                            onSelectOption = viewModel::selectOption,
                            onSubmit = viewModel::submitAnswer,
                            onMarkRead = viewModel::markRead,
                            onNext = viewModel::nextQuestion,
                            onToggleBackground = viewModel::toggleBackground,
                        )

                        AppDestination.PROFILE -> ProfileScreen(
                            state = state,
                            onReviewWrong = { viewModel.startPractice(onlyWrong = true) },
                            onContinue = { viewModel.startPractice() },
                            onClearProgress = viewModel::clearProgress,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = ReadLearnColors.Coral)
            Spacer(Modifier.height(16.dp))
            Text("正在整理题库…", color = ReadLearnColors.Muted)
        }
    }
}

@Composable
private fun ErrorState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ReadLearnColors.Panel,
            border = BorderStroke(1.dp, ReadLearnColors.Line),
        ) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.WarningAmber, null, tint = ReadLearnColors.Coral, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(12.dp))
                Text("题库暂时打不开", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(message, color = ReadLearnColors.Muted, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun HomeScreen(
    state: LearningUiState,
    onContinue: () -> Unit,
    onOpenLibrary: (String) -> Unit,
) {
    val current = state.questions.firstOrNull { it.id == state.currentQuestionId }
    val chapterQuestions = state.questions.filter { it.chapterId == current?.chapterId }
    val completed = chapterQuestions.count { it.id in state.progress.completedIds }
    val total = chapterQuestions.size.coerceAtLeast(1)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Text("READLEARN", color = ReadLearnColors.Teal, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text("今天，学一点", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(6.dp))
            Text("把碎片时间，变成确定的进步。", color = ReadLearnColors.Muted, fontSize = 17.sp)
        }
        item {
            ContinueCard(
                chapterName = current?.chapter ?: "第一章 · 政治",
                completed = completed,
                total = total,
                onContinue = onContinue,
            )
        }
        item {
            SectionHeader(title = "你的题库", trailing = "${state.questions.size} 题 · ${state.documents.size} 份")
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 360.dp) 1 else 2
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.documents.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { document ->
                                val questions = state.questions.filter { it.documentId == document.id }
                                DocumentCard(
                                    document = document,
                                    total = questions.size,
                                    completed = questions.count { it.id in state.progress.completedIds },
                                    onClick = { onOpenLibrary(document.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1 && columns == 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item {
            GoalStrip(
                title = "今日小目标",
                body = "再完成 6 题，就能保持连续学习。",
                onClick = onContinue,
            )
        }
    }
}

@Composable
private fun ContinueCard(
    chapterName: String,
    completed: Int,
    total: Int,
    onContinue: () -> Unit,
) {
    val progress = (completed.toFloat() / total).coerceIn(0f, 1f)
    Card(
        colors = CardDefaults.cardColors(containerColor = ReadLearnColors.Ink),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text("继续学习", color = ReadLearnColors.Yellow, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Text(chapterName, color = ReadLearnColors.White, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text("已完成 $completed / $total 题 · 可随时重练", color = ColorTokens.LightMuted)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = ReadLearnColors.Coral),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                ) {
                    Text("继续练习")
                }
            }
            Box(
                modifier = Modifier.size(70.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    color = ReadLearnColors.Teal,
                    trackColor = ColorTokens.DarkTrack,
                    strokeWidth = 7.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                Text("${(progress * 100).toInt()}%", color = ReadLearnColors.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DocumentCard(
    document: LearningDocument,
    total: Int,
    completed: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = (completed.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val accent = if (document.sortOrder % 2 == 0) ReadLearnColors.Teal else ReadLearnColors.Coral
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = ReadLearnColors.Panel,
        border = BorderStroke(1.dp, ReadLearnColors.Line),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(document.label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(
                if (document.id == LearningDocument.UPPER.id) "常识 · 言语" else if (document.id == LearningDocument.LOWER.id) "数量 · 判断" else "离线题库",
                color = ReadLearnColors.Muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = accent,
                trackColor = ReadLearnColors.Line,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.height(8.dp))
            Text("已完成 $completed / $total", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun GoalStrip(title: String, body: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = ReadLearnColors.TealSoft,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = ReadLearnColors.Teal, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(body, color = ReadLearnColors.Ink, fontWeight = FontWeight.Medium)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ReadLearnColors.Teal)
        }
    }
}

@Composable
private fun LibraryScreen(
    state: LearningUiState,
    onDocumentSelected: (String) -> Unit,
    onChapterSelected: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val summaries = state.questions
        .filter { it.documentId == state.selectedDocumentId }
        .groupBy { it.chapterId }
        .map { (chapterId, questions) ->
            val first = questions.first()
            ChapterRowData(
                id = chapterId,
                name = first.chapter,
                count = questions.size,
                completed = questions.count { it.id in state.progress.completedIds },
            )
        }
        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("题库", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(6.dp))
            Text("离线资料，按章节慢慢吃透", color = ReadLearnColors.Muted, fontSize = 17.sp)
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(24.dp))
                    .background(ReadLearnColors.Panel)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                state.documents.forEach { document ->
                    SegmentButton(
                        text = document.label,
                        selected = state.selectedDocumentId == document.id,
                        onClick = { onDocumentSelected(document.id) },
                        modifier = Modifier.width(96.dp),
                    )
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ReadLearnColors.Panel,
                border = BorderStroke(1.dp, ReadLearnColors.Line),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = ReadLearnColors.Muted)
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ReadLearnColors.Ink),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (query.isEmpty()) Text("搜索章节或题干关键词", color = ReadLearnColors.Muted)
                            inner()
                        },
                    )
                }
            }
        }
        item {
            val selectedDocument = state.documents.firstOrNull { it.id == state.selectedDocumentId }
            SectionHeader(
                title = "${selectedDocument?.label ?: "题库"} · ${state.questions.count { it.documentId == state.selectedDocumentId }} 题",
                trailing = "按顺序",
            )
        }
        if (summaries.isEmpty()) {
            item { EmptyStateCard("没有找到匹配章节") }
        } else {
            items(summaries, key = { it.id }) { chapter ->
                ChapterRow(chapter = chapter, onClick = { onChapterSelected(chapter.id) })
            }
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ReadLearnColors.TealSoft,
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("浏览完一个章节后，进入练习把知识变成记忆。", modifier = Modifier.padding(16.dp), color = ReadLearnColors.Teal, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private data class ChapterRowData(
    val id: String,
    val name: String,
    val count: Int,
    val completed: Int,
)

@Composable
private fun SegmentButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) ReadLearnColors.Ink else ReadLearnColors.Panel,
        shape = RoundedCornerShape(20.dp),
    ) {
        Text(text, modifier = Modifier.padding(vertical = 11.dp), textAlign = TextAlign.Center, color = if (selected) ReadLearnColors.White else ReadLearnColors.Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun ChapterRow(chapter: ChapterRowData, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = ReadLearnColors.Panel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ReadLearnColors.Line),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(chapter.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text("${chapter.count} 题 · 已完成 ${chapter.completed}", color = ReadLearnColors.Muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                LinearProgressIndicator(
                    progress = { (chapter.completed.toFloat() / chapter.count.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    color = if (chapter.completed > 0) ReadLearnColors.Teal else ReadLearnColors.Line,
                    trackColor = ReadLearnColors.Line,
                    modifier = Modifier.width(30.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "进入章节", tint = ReadLearnColors.Teal, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PracticeScreen(
    state: LearningUiState,
    question: LearningQuestion?,
    backgrounds: List<LearningBackground>,
    onSelectOption: (String) -> Unit,
    onSubmit: () -> Unit,
    onMarkRead: () -> Unit,
    onNext: () -> Unit,
    onToggleBackground: () -> Unit,
) {
    if (question == null) {
        EmptyStateCard(
            if (state.reviewWrong) "错题已复习完，继续保持" else "当前没有可练习的题目",
            Modifier.fillMaxSize().padding(20.dp),
        )
        return
    }
    val selected = state.selectedOption
    val isCorrect = question.answerKey != null && selected == question.answerKey
    val practicePool = state.questions.filter { candidate ->
        (state.selectedChapterId == null || candidate.chapterId == state.selectedChapterId) &&
            (state.reviewWrong || state.selectedChapterId != null || candidate.documentId == question.documentId) &&
            (!state.reviewWrong || candidate.id in state.progress.wrongIds)
    }
    val poolCount = practicePool.size.coerceAtLeast(1)
    val position = practicePool.indexOf(question).coerceAtLeast(0) + 1

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("练习", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            Text("${position.toString().padStart(2, '0')} / $poolCount", color = ReadLearnColors.Teal, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { (position.toFloat() / poolCount).coerceIn(0f, 1f) },
            color = ReadLearnColors.Teal,
            trackColor = ReadLearnColors.Line,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Spacer(Modifier.height(20.dp))
        Surface(color = ReadLearnColors.TealSoft, shape = RoundedCornerShape(14.dp)) {
            val documentLabel = state.documents.firstOrNull { it.id == question.documentId }?.label ?: "题库"
            Text("$documentLabel · ${question.chapter}", modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = ReadLearnColors.Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(18.dp))
        Text(question.prompt.ifBlank { "这道题的题干排版不完整，请阅读解析。" }, style = MaterialTheme.typography.titleLarge, lineHeight = 28.sp)
        if (question.title.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(question.title, color = ReadLearnColors.Muted, fontSize = 13.sp)
        }
        if (backgrounds.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            if (state.showBackground) {
                backgrounds.forEach { background -> BackgroundCard(background) }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onToggleBackground,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text("返回答题")
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleBackground),
                    color = ReadLearnColors.TealSoft,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = ReadLearnColors.Teal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("重新学习本题涉及的知识", color = ReadLearnColors.Teal, fontWeight = FontWeight.Bold)
                            Text(
                                backgrounds.joinToString("、") { it.topic },
                                color = ReadLearnColors.Muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ReadLearnColors.Teal, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        if (question.options.isEmpty()) {
            ReaderModeCard(question = question, submitted = state.submitted, onMarkRead = onMarkRead)
            if (state.submitted) {
                Spacer(Modifier.height(12.dp))
                ResultActions(onNext = onNext)
            }
        } else {
            question.options.forEach { option ->
                OptionRow(
                    option = option,
                    selected = selected == option.key,
                    enabled = !state.submitted,
                    onClick = { onSelectOption(option.key) },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (state.submitted) {
                FeedbackCard(question = question, selected = selected, isCorrect = isCorrect)
                Spacer(Modifier.height(12.dp))
                ResultActions(onNext = onNext)
            } else {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onSubmit,
                    enabled = selected != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ReadLearnColors.Coral),
                    shape = RoundedCornerShape(24.dp),
                ) { Text(if (question.answerKey == null) "查看解析" else "提交答案") }
                Spacer(Modifier.height(14.dp))
                Surface(color = ReadLearnColors.Panel, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ReadLearnColors.Line)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ReadLearnColors.Coral, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("提交后查看解析与解题提示", color = ReadLearnColors.Muted, fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun BackgroundCard(background: LearningBackground) {
    Surface(color = ReadLearnColors.Panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, ReadLearnColors.Line)) {
        Column(Modifier.padding(18.dp)) {
            Text(background.topic, color = ReadLearnColors.Teal, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(background.body, color = ReadLearnColors.Ink, lineHeight = 22.sp)
            if (background.sourceLabel.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text("来源：${background.sourceLabel}", color = ReadLearnColors.Muted, fontSize = 12.sp)
            }
            if (background.sourceUrl.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(background.sourceUrl, color = ReadLearnColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun OptionRow(option: AnswerOption, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        color = if (selected) ReadLearnColors.TealSoft else ReadLearnColors.Panel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ReadLearnColors.Teal else ReadLearnColors.Line),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = if (selected) ReadLearnColors.Teal else ReadLearnColors.Paper,
                shape = RoundedCornerShape(14.dp),
                border = if (selected) null else BorderStroke(1.dp, ReadLearnColors.Line),
            ) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    Text(option.key, textAlign = TextAlign.Center, color = if (selected) ReadLearnColors.White else ReadLearnColors.Muted, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(option.text, modifier = Modifier.weight(1f), lineHeight = 21.sp)
            if (selected) Icon(Icons.Default.Check, contentDescription = "已选择", tint = ReadLearnColors.Teal, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ReaderModeCard(question: LearningQuestion, submitted: Boolean, onMarkRead: () -> Unit) {
    Surface(color = ReadLearnColors.Panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, ReadLearnColors.Line)) {
        Column(Modifier.padding(18.dp)) {
            Text("阅读模式", color = ReadLearnColors.Coral, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("这道题的选项排版不完整，保留原文供你理解。", color = ReadLearnColors.Muted, fontSize = 13.sp)
            if (submitted) {
                Spacer(Modifier.height(16.dp))
                FeedbackText(question)
            } else {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onMarkRead, colors = ButtonDefaults.buttonColors(containerColor = ReadLearnColors.Coral), shape = RoundedCornerShape(24.dp)) {
                    Text("标记已阅读")
                }
            }
        }
    }
}

@Composable
private fun FeedbackCard(question: LearningQuestion, selected: String?, isCorrect: Boolean) {
    Surface(
        color = if (question.answerKey == null) ReadLearnColors.TealSoft else if (isCorrect) ReadLearnColors.TealSoft else Color(0xFFF8E1D8),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                when {
                    question.answerKey == null -> "答案暂缺，先记住思路"
                    isCorrect -> "答对了，保持这个节奏"
                    else -> "再想一遍，解析会帮你找到关键"
                },
                color = if (question.answerKey == null || isCorrect) ReadLearnColors.Teal else ReadLearnColors.Coral,
                fontWeight = FontWeight.Bold,
            )
            if (question.answerKey != null) {
                Spacer(Modifier.height(6.dp))
                Text("你的答案：${selected ?: "未选择"} · 正确答案：${question.answerKey}", color = ReadLearnColors.Ink, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            FeedbackText(question)
        }
    }
}

@Composable
private fun FeedbackText(question: LearningQuestion) {
    if (question.explanation.isNotBlank()) {
        Text("解析", color = ReadLearnColors.Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(question.explanation, color = ReadLearnColors.Ink, lineHeight = 21.sp)
    }
    if (question.hint.isNotBlank()) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ReadLearnColors.Coral, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(question.hint, color = ReadLearnColors.Muted, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun ResultActions(onNext: () -> Unit) {
    Button(
        onClick = onNext,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ReadLearnColors.Coral),
    ) {
        Text("下一题")
        Spacer(Modifier.width(5.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ProfileScreen(
    state: LearningUiState,
    onReviewWrong: () -> Unit,
    onContinue: () -> Unit,
    onClearProgress: () -> Unit,
) {
    var showClearProgressDialog by rememberSaveable { mutableStateOf(false) }
    val total = state.questions.size.coerceAtLeast(1)
    val completed = state.progress.completedIds.size
    val wrong = state.progress.wrongIds.size
    val pending = (total - completed).coerceAtLeast(0)
    val recentQuestion = state.questions.firstOrNull { it.id == state.progress.lastQuestionId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("我的学习", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(6.dp))
            Text("每一次复习，都在让答案更稳。", color = ReadLearnColors.Muted, fontSize = 17.sp)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = ReadLearnColors.Ink), shape = RoundedCornerShape(24.dp)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("已完成进度", color = ReadLearnColors.Yellow, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("$completed / $total 题", color = ReadLearnColors.White, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(5.dp))
                        Text("已完成题目可随时重练，继续保持节奏。", color = ColorTokens.LightMuted, fontSize = 13.sp)
                    }
                    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(progress = { (completed.toFloat() / total).coerceIn(0f, 1f) }, color = ReadLearnColors.Teal, trackColor = ColorTokens.DarkTrack, strokeWidth = 9.dp, modifier = Modifier.fillMaxSize())
                        Text("${(completed * 100 / total)}", color = ReadLearnColors.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    }
                }
            }
        }
        item { SectionHeader("今天复习什么？", "") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                ReviewCard("$wrong", "道错题", "开始复习  →", ReadLearnColors.Coral, onReviewWrong, Modifier.weight(1f))
                ReviewCard("$pending", "道未做", "继续积累  →", ReadLearnColors.TealSoft, onContinue, Modifier.weight(1f), textColor = ReadLearnColors.Teal)
            }
        }
        item { SectionHeader("最近学习", "") }
        item {
            Surface(color = ReadLearnColors.Panel, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ReadLearnColors.Line), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("最近打开的题目", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            recentQuestion?.let { question ->
                                val documentLabel = state.documents.firstOrNull { it.id == question.documentId }?.label ?: "题库"
                                "$documentLabel · ${question.chapter} · ${question.title}"
                            } ?: "还没有学习记录",
                            color = ReadLearnColors.Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "继续", tint = ReadLearnColors.Teal)
                }
            }
        }
        item {
            Surface(color = ReadLearnColors.Panel, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ReadLearnColors.Line), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = ReadLearnColors.Muted)
                    Spacer(Modifier.width(10.dp))
                    Text("进度只保存在本机，不上传题库内容。", color = ReadLearnColors.Muted, fontSize = 13.sp)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { showClearProgressDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Text("清空学习进度")
            }
        }
    }

    if (showClearProgressDialog) {
        AlertDialog(
            onDismissRequest = { showClearProgressDialog = false },
            title = { Text("清空学习进度？") },
            text = { Text("将清除已完成记录、错题记录和最近学习位置，但不会删除题库内容。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearProgressDialog = false
                        onClearProgress()
                    },
                ) {
                    Text("清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearProgressDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun ReviewCard(number: String, label: String, action: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit, modifier: Modifier, textColor: androidx.compose.ui.graphics.Color = ReadLearnColors.White) {
    Surface(modifier = modifier.clickable(onClick = onClick), color = color, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(number, color = textColor, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(label, color = textColor, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(12.dp))
            Text(action, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.weight(1f))
        if (trailing.isNotBlank()) Text(trailing, color = ReadLearnColors.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun EmptyStateCard(message: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = ReadLearnColors.Panel, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, ReadLearnColors.Line)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = ReadLearnColors.Teal, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(10.dp))
            Text(message, color = ReadLearnColors.Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ReadLearnBottomBar(selected: AppDestination, onSelect: (AppDestination) -> Unit) {
    NavigationBar(
        containerColor = ReadLearnColors.Panel,
        tonalElevation = 0.dp,
    ) {
        val items = listOf(
            Triple(AppDestination.HOME, Icons.Default.Home, "首页"),
            Triple(AppDestination.LIBRARY, Icons.AutoMirrored.Filled.MenuBook, "题库"),
            Triple(AppDestination.PRACTICE, Icons.Default.Bolt, "练习"),
            Triple(AppDestination.PROFILE, Icons.Default.Person, "我的"),
        )
        items.forEach { (destination, icon, label) ->
            NavigationBarItem(
                selected = selected == destination,
                onClick = { onSelect(destination) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = ReadLearnColors.Teal,
                    selectedTextColor = ReadLearnColors.Teal,
                    indicatorColor = ReadLearnColors.TealSoft,
                    unselectedIconColor = ReadLearnColors.Muted,
                    unselectedTextColor = ReadLearnColors.Muted,
                ),
            )
        }
    }
}

private object ColorTokens {
    val LightMuted = androidx.compose.ui.graphics.Color(0xFFB9C8C1)
    val DarkTrack = androidx.compose.ui.graphics.Color(0xFF30423F)
}

