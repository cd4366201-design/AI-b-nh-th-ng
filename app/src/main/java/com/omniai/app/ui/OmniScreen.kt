package com.omniai.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omniai.app.ChatViewModel
import com.omniai.app.data.ChatMessage
import com.omniai.app.data.Conversation
import com.omniai.app.data.Project

private enum class Page { CHAT, HISTORY, PROJECTS, IMAGE, VIDEO }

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
    var darkTheme by rememberSaveable { mutableStateOf(vm.useDarkTheme()) }
    var page by rememberSaveable { mutableStateOf(Page.CHAT) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showProjectDialog by rememberSaveable { mutableStateOf(false) }

    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            topBar = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OmniAI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { page = Page.HISTORY }) {
                            Icon(Icons.Default.History, contentDescription = "Lịch sử")
                        }
                        IconButton(onClick = { vm.newConversation(); page = Page.CHAT }) {
                            Icon(Icons.Default.Add, contentDescription = "Cuộc trò chuyện mới")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Cài đặt")
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PageButton("Trò chuyện", page == Page.CHAT) { page = Page.CHAT }
                        PageButton("Lịch sử", page == Page.HISTORY) { page = Page.HISTORY }
                        PageButton("Dự án", page == Page.PROJECTS) { page = Page.PROJECTS }
                        PageButton("Ảnh", page == Page.IMAGE) { page = Page.IMAGE }
                        PageButton("Video", page == Page.VIDEO) { page = Page.VIDEO }
                    }
                    Divider()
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
                Page.PROJECTS -> ProjectsPage(
                    vm = vm,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    onCreate = { showProjectDialog = true },
                    onSelect = { project ->
                        vm.newConversation(project.id)
                        page = Page.CHAT
                    }
                )
                Page.IMAGE -> ImageStudioPage(modifier = Modifier.fillMaxSize().padding(padding))
                Page.VIDEO -> VideoStudioPage(modifier = Modifier.fillMaxSize().padding(padding))
            }
        }

        if (showSettings) {
            ConnectionDialog(
                vm = vm,
                darkTheme = darkTheme,
                onDarkThemeChange = {
                    darkTheme = it
                    vm.setDarkTheme(it)
                },
                onDismiss = { showSettings = false }
            )
        }
        if (showProjectDialog) {
            ProjectDialog(
                onDismiss = { showProjectDialog = false },
                onCreate = { vm.addProject(it); showProjectDialog = false }
            )
        }
    }
}

@Composable
private fun PageButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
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
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    var webSearchEnabled by rememberSaveable { mutableStateOf(false) }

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
        if (error != null) {
            Text(
                error.orEmpty(),
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(10.dp),
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
        if (messages.isEmpty()) {
            Text(
                "Xin chào! Hỏi OmniAI về lập trình, học tập, sáng tạo hoặc công việc.\n\n" +
                    "Chế độ online cần API key. Mô hình GGUF offline chưa được đóng gói trong bản mã nguồn này.",
                modifier = Modifier.padding(20.dp),
                style = MaterialTheme.typography.bodyLarge
            )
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
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("OmniAI đang trả lời…")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(onClick = onImport) { Icon(Icons.Default.AttachFile, contentDescription = "Đính kèm tệp") }
            IconButton(onClick = onVoiceInput) { Icon(Icons.Default.Mic, contentDescription = "Nhập bằng giọng nói") }
            IconButton(onClick = { webSearchEnabled = !webSearchEnabled }) {
                Icon(
                    Icons.Default.Language,
                    contentDescription = "Tìm kiếm web",
                    tint = if (webSearchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
                    vm.send(content, webSearchEnabled)
                }),
                decorationBox = { inner ->
                    Box {
                        if (draft.isEmpty()) Text("Nhập tin nhắn…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                }
            )
            IconButton(
                enabled = !busy && draft.isNotBlank(),
                onClick = {
                    val content = draft
                    draft = ""
                    vm.send(content, webSearchEnabled)
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi")
            }
        }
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
                containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("OmniAI", fontWeight = FontWeight.SemiBold)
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
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Giao diện tối")
                    Spacer(Modifier.weight(1f))
                    Switch(checked = darkTheme, onCheckedChange = onDarkThemeChange)
                }
                Text("Offline GGUF: chưa khả dụng trong bản này.", color = MaterialTheme.colorScheme.error)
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
