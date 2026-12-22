package com.omniai.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omniai.app.ChatViewModel
import com.omniai.app.data.ChatMessage
import com.omniai.app.data.Conversation
import com.omniai.app.data.Project

private enum class Page { CHAT, HISTORY }

@Composable
private fun AuraParticles(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aura")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle-drift"
    )
    Canvas(modifier) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x443D2D75), Color(0x22202D68), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.14f),
                radius = size.minDimension * 0.72f
            ),
            size = size
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x22345A88), Color.Transparent),
                center = Offset(size.width * 0.9f, size.height * 0.58f),
                radius = size.minDimension * 0.58f
            ),
            size = size
        )
        repeat(30) { index ->
            val seed = index * 2.3999632f
            val x = ((0.5f + 0.46f * cos(seed + phase * 0.15f)) * size.width)
            val y = ((0.5f + 0.47f * sin(seed * 1.7f + phase * (0.25f + index % 4 * 0.04f))) * size.height)
            val pulse = 0.5f + 0.5f * sin(phase * 1.8f + index)
            drawCircle(
                color = if (index % 3 == 0) Color(0x99B7A2FF) else Color(0x7767E8F9),
                radius = 1.2f + pulse * 1.5f,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
fun OmniScreen(
    onImport: () -> Unit,
    onVoiceInput: () -> Unit,
    onSpeak: (String) -> Unit,
    importedContent: String?,
    onImportedContentConsumed: () -> Unit,
    speechText: String?,
    onSpeechConsumed: () -> Unit
) {
    val vm: ChatViewModel = viewModel(
        factory = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory
            .getInstance(LocalContext.current.applicationContext as android.app.Application)
    )
    var page by rememberSaveable { mutableStateOf(Page.CHAT) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080B18)) {
        Box(Modifier.fillMaxSize()) {
            AuraParticles(Modifier.fillMaxSize())
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFB7A2FF),
                secondary = Color(0xFF67E8F9),
                background = Color.Transparent,
                surface = Color(0xE6101528),
                surfaceVariant = Color(0xFF171D34),
                onSurface = Color(0xFFF0F1FF),
                onSurfaceVariant = Color(0xFFB5BAD0)
            )) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0),
                    topBar = {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("LuaForge AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Lua & Roblox Luau • viết, sửa, giải thích", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB5BAD0))
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { page = Page.HISTORY }) {
                                Icon(Icons.Default.History, contentDescription = "Lịch sử")
                            }
                            IconButton(onClick = { vm.newConversation(); page = Page.CHAT }) {
                                Icon(Icons.Default.Add, contentDescription = "Chat mới")
                            }
                            IconButton(onClick = { showSettings = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "Cài đặt API")
                            }
                        }
                    }
                ) { padding ->
                    when (page) {
                        Page.CHAT -> ChatPage(
                            vm = vm,
                            modifier = Modifier.fillMaxSize().padding(padding),
                            onImport = onImport,
                            onVoiceInput = onVoiceInput,
                            onSpeak = onSpeak,
                            importedContent = importedContent,
                            onImportedContentConsumed = onImportedContentConsumed,
                            speechText = speechText,
                            onSpeechConsumed = onSpeechConsumed
                        )
                        Page.HISTORY -> HistoryPage(
                            vm = vm,
                            modifier = Modifier.fillMaxSize().padding(padding),
                            onSelect = { vm.selectConversation(it.id); page = Page.CHAT }
                        )
                    }
                }

                if (showSettings) {
                    ConnectionDialog(
                        vm = vm,
                        onDismiss = { showSettings = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatPage(
    vm: ChatViewModel,
    modifier: Modifier,
    onImport: () -> Unit,
    onVoiceInput: () -> Unit,
    onSpeak: (String) -> Unit,
    importedContent: String?,
    onImportedContentConsumed: () -> Unit,
    speechText: String?,
    onSpeechConsumed: () -> Unit
) {
    val messages by vm.messages.collectAsState()
    val busy by vm.busy.collectAsState()
    val error by vm.error.collectAsState()
    val generationJob by vm.generationJob.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(importedContent) {
        if (importedContent != null) {
            draft = importedContent
            onImportedContentConsumed()
        }
    }
    LaunchedEffect(speechText) {
        if (!speechText.isNullOrBlank()) {
            draft = speechText
            onSpeechConsumed()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    Column(modifier.imePadding()) {
        if (error != null || generationJob?.status == "failed") {
            Text(
                error ?: generationJob?.error.orEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .background(Color(0xFF3A1D36), RoundedCornerShape(12.dp)).padding(12.dp),
                color = Color(0xFFFFB8C6)
            )
        }
        if (messages.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("✦", style = MaterialTheme.typography.displaySmall, color = Color(0xFF9B7CFF))
                Text("Code Lua. Ý tưởng của bạn.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tạo script hoàn chỉnh, giải thích từng dòng, tìm lỗi và chuyển ý tưởng Roblox thành Luau.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB5BAD0)
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPrompt("Tạo script") { draft = "Viết script Lua hoàn chỉnh cho: " }
                    QuickPrompt("Sửa lỗi") { draft = "Tìm lỗi và sửa đoạn Lua này, giải thích nguyên nhân:\n" }
                    QuickPrompt("Giải thích") { draft = "Giải thích chi tiết đoạn Lua sau:\n" }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message, onSpeak)
                }
            }
        }
        if (busy) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Đang viết và rà soát mã Lua…", color = Color(0xFFC9BEFF))
            }
        } else if (generationJob?.status == "done") {
            Text(
                "✓ Script đã hoàn thành",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                color = Color(0xFF8EE6C2),
                style = MaterialTheme.typography.labelMedium
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                .background(Color(0xE6101528), RoundedCornerShape(26.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(onClick = onImport) { Icon(Icons.Default.AttachFile, contentDescription = "Đính kèm mã nguồn") }
            IconButton(onClick = onVoiceInput) { Icon(Icons.Default.Mic, contentDescription = "Nhập bằng giọng nói") }
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f).background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(20.dp)
                ).padding(horizontal = 14.dp, vertical = 12.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(onSend = {
                    val content = draft
                    draft = ""
                    vm.send(content)
                }),
                decorationBox = { inner ->
                    Box {
                        if (draft.isEmpty()) Text("Mô tả script Lua bạn cần…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                }
            )
            IconButton(
                enabled = !busy && draft.isNotBlank(),
                onClick = {
                    val content = draft
                    draft = ""
                    vm.send(content)
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi")
            }
        }
    }
}

@Composable
private fun QuickPrompt(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(18.dp)) {
        Text(label, color = Color(0xFFD8CCFF))
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, onSpeak: (String) -> Unit) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.97f),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) Color(0xFF302A52) else Color(0xE6101528)
            )
        ) {
            Column(Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("LuaForge", fontWeight = FontWeight.SemiBold, color = Color(0xFFC9BEFF))
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onSpeak(message.content) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.VolumeUp, contentDescription = "Đọc câu trả lời", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                MessageParts(message.content)
            }
        }
    }
}

private data class ContentPart(val text: String, val code: Boolean, val language: String = "")

private fun splitMessage(text: String): List<ContentPart> {
    val pattern = Regex("```([A-Za-z0-9_+#.-]*)\\s*\\n([\\s\\S]*?)```")
    val parts = mutableListOf<ContentPart>()
    var cursor = 0
    pattern.findAll(text).forEach { match ->
        if (match.range.first > cursor) parts += ContentPart(text.substring(cursor, match.range.first), false)
        parts += ContentPart(match.groupValues[2].trimEnd(), true, match.groupValues[1])
        cursor = match.range.last + 1
    }
    if (cursor < text.length) parts += ContentPart(text.substring(cursor), false)
    if (parts.isEmpty()) parts += ContentPart(text, false)
    return parts
}

@Composable
private fun MessageParts(text: String) {
    splitMessage(text).forEach { part ->
        if (part.code) {
            CodeCard(part)
        } else {
            val annotated = remember(part.text) { linkedText(part.text) }
            val context = LocalContext.current
            SelectionContainer {
                ClickableText(
                    text = annotated,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    onClick = { offset ->
                        annotated.getStringAnnotations("url", offset, offset).firstOrNull()?.let { annotation ->
                            val uri = runCatching { android.net.Uri.parse(annotation.item) }.getOrNull()
                            if (uri?.scheme == "https" || uri?.scheme == "http") {
                                runCatching {
                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}

private fun linkedText(text: String): AnnotatedString {
    val pattern = Regex("""\[([^\]]+)]\((https?://[^)\s]+)\)""")
    val builder = AnnotatedString.Builder()
    var cursor = 0
    pattern.findAll(text).forEach { match ->
        builder.append(text.substring(cursor, match.range.first))
        val start = builder.length
        builder.append(match.groupValues[1])
        builder.addStringAnnotation("url", match.groupValues[2], start, builder.length)
        cursor = match.range.last + 1
    }
    builder.append(text.substring(cursor))
    return builder.toAnnotatedString()
}

@Composable
private fun CodeCard(part: ContentPart) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(part.text) }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(part.language.ifBlank { "code" }, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { clipboard.setText(AnnotatedString(part.text)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Sao chép")
                }
                TextButton(onClick = { saveLauncher.launch("omniai-code.txt") }) { Text("Lưu") }
            }
            SelectionContainer {
                Text(
                    highlightCode(part.text),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun highlightCode(code: String): AnnotatedString {
    val tokens = Regex(
        "(?m)(//.*?$|#.*?$|\"(?:\\\\.|[^\"])*\"|'(?:\\\\.|[^'])*'|`[^`]*`|\\b(?:fun|val|var|class|object|return|if|else|for|while|when|true|false|null|def|import|from|const|let|function|async|await|public|private|static|void|int|string|SELECT|FROM|WHERE)\\b|\\b\\d+(?:\\.\\d+)?\\b)"
    )
    val builder = AnnotatedString.Builder()
    var offset = 0
    tokens.findAll(code).forEach { match ->
        builder.append(code.substring(offset, match.range.first))
        val token = match.value
        val color = when {
            token.startsWith("//") || token.startsWith("#") -> Color(0xFF78909C)
            token.startsWith("\"") || token.startsWith("'") || token.startsWith("`") -> Color(0xFF2E7D32)
            token.firstOrNull()?.isDigit() == true -> Color(0xFFEF6C00)
            else -> Color(0xFF5C6BC0)
        }
        builder.pushStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium))
        builder.append(token)
        builder.pop()
        offset = match.range.last + 1
    }
    builder.append(code.substring(offset))
    return builder.toAnnotatedString()
}

@Composable
private fun HistoryPage(vm: ChatViewModel, modifier: Modifier, onSelect: (Conversation) -> Unit) {
    val results by vm.searchResults.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier.padding(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; vm.search(it) },
            label = { Text("Tìm cuộc trò chuyện") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(results, key = { it.id }) { conversation ->
                ConversationRow(conversation, onClick = { onSelect(conversation) })
            }
        }
    }
}

@Composable
private fun ConversationRow(conversation: Conversation, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.History, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(conversation.title, fontWeight = FontWeight.Medium)
            Text(
                java.text.DateFormat.getDateTimeInstance().format(java.util.Date(conversation.updatedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProjectsPage(
    vm: ChatViewModel,
    modifier: Modifier,
    onCreate: () -> Unit,
    onSelect: (Project) -> Unit
) {
    val projects by vm.projects.collectAsState()
    Column(modifier.padding(12.dp)) {
        OutlinedButton(onClick = onCreate) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(" Tạo dự án")
        }
        if (projects.isEmpty()) {
            Text("Dự án giúp nhóm các cuộc trò chuyện theo chủ đề.", modifier = Modifier.padding(top = 16.dp))
        } else {
            LazyColumn {
                items(projects, key = { it.id }) { project ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(project) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(project.name)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo dự án") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên dự án") })
        },
        confirmButton = { TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Tạo") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun ConnectionDialog(
    vm: ChatViewModel,
    onDismiss: () -> Unit
) {
    val settings = remember { vm.connectionSettings() }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var endpoint by rememberSaveable { mutableStateOf(settings.second) }
    var model by rememberSaveable { mutableStateOf(settings.third) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cài đặt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (vm.hasApiKey()) "API key đã được lưu mã hóa trên thiết bị." else "Chưa cấu hình API key.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API key") },
                    placeholder = { Text("Để trống để giữ key hiện tại") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("Chat Completions endpoint (HTTPS)") },
                    singleLine = true
                )
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Tên model") }, singleLine = true)
                Text("LuaForge sử dụng giao diện tối aura.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (problem != null) Text(problem.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.saveConnection(apiKey, endpoint, model)
                problem = if (vm.error.value != null) vm.error.value else null
                if (problem == null) onDismiss()
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}
