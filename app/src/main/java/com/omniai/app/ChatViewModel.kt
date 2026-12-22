package com.omniai.app

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.ContextCompat
import com.omniai.app.data.ChatMessage
import com.omniai.app.data.Conversation
import com.omniai.app.data.GenerationJob
import com.omniai.app.data.OmniDatabase
import com.omniai.app.data.Project
import com.omniai.app.security.KeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = OmniDatabase.get(application).dao()
    private val vault = KeyVault(application)
    private val selectedId = MutableStateFlow("")
    private val searchQuery = MutableStateFlow("")
    private val _busy = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    private val pendingConversationSaves = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    val conversations: StateFlow<List<Conversation>> = dao.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val projects: StateFlow<List<Project>> = dao.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val searchResults: StateFlow<List<Conversation>> = searchQuery
        .flatMapLatest { query ->
            if (query.isBlank()) dao.observeConversations() else dao.searchConversations(query.trim())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val error: StateFlow<String?> = _error

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<ChatMessage>> = selectedId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(emptyList()) else dao.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentConversationId: StateFlow<String> = selectedId
    val generationJob: StateFlow<GenerationJob?> = selectedId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(null) else dao.observeGenerationJob(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val busy: StateFlow<Boolean> = generationJob
        .map { it?.status == LuaGenerationService.STATUS_QUEUED || it?.status == LuaGenerationService.STATUS_RUNNING }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            dao.observeConversations().first().firstOrNull()?.let { selectedId.value = it.id }
                ?: createConversation()
        }
    }

    fun search(query: String) {
        searchQuery.value = query
    }

    fun selectConversation(id: String) {
        selectedId.value = id
        _error.value = null
    }

    fun newConversation(projectId: String? = null) {
        val conversation = newConversationRecord(projectId)
        val saved = CompletableDeferred<Unit>()
        pendingConversationSaves[conversation.id] = saved
        selectedId.value = conversation.id
        viewModelScope.launch(Dispatchers.IO) {
            try {
                dao.saveConversation(conversation)
                saved.complete(Unit)
            } catch (e: Exception) {
                saved.completeExceptionally(e)
                _error.value = e.message ?: "Không thể tạo cuộc trò chuyện."
            } finally {
                pendingConversationSaves.remove(conversation.id)
            }
        }
    }

    fun addProject(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.addProject(Project(UUID.randomUUID().toString(), cleanName, System.currentTimeMillis()))
        }
    }

    fun hasApiKey(): Boolean = try {
        !vault.readApiKey().isNullOrBlank()
    } catch (_: Exception) {
        false
    }

    fun saveConnection(apiKey: String, endpoint: String, model: String) {
        try {
            require(endpoint.startsWith("https://")) { "API endpoint phải dùng HTTPS." }
            require(model.isNotBlank()) { "Tên model không được để trống." }
            if (apiKey.isNotBlank()) vault.saveApiKey(apiKey)
            vault.saveEndpoint(endpoint)
            vault.saveModel(model)
            _error.value = null
        } catch (e: Exception) {
            _error.value = e.message ?: "Không thể lưu cài đặt kết nối."
        }
    }

    fun connectionSettings(): Triple<String, String, String> =
        Triple("", vault.endpoint(), vault.model())

    fun useDarkTheme(): Boolean =
        getApplication<Application>().getSharedPreferences("ui-settings", 0)
            .getBoolean("dark-theme", true)

    fun setDarkTheme(enabled: Boolean) {
        getApplication<Application>().getSharedPreferences("ui-settings", 0)
            .edit().putBoolean("dark-theme", enabled).apply()
    }

    fun send(text: String) {
        val content = text.trim()
        if (content.isEmpty() || _busy.value || busy.value) return
        if (!hasApiKey()) {
            _error.value = "Hãy thêm API key trong Cài đặt trước khi gửi tin nhắn."
            return
        }
        val conversationId = selectedId.value
        if (conversationId.isBlank()) {
            _error.value = "Đang khởi tạo cuộc trò chuyện. Vui lòng thử lại."
            return
        }

        _busy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            _error.value = null
            try {
                pendingConversationSaves[conversationId]?.await()
                val oldJob = dao.getGenerationJob(conversationId)
                check(oldJob?.status != LuaGenerationService.STATUS_RUNNING &&
                    oldJob?.status != LuaGenerationService.STATUS_QUEUED
                ) { "Yêu cầu trước vẫn đang chạy." }
                val now = System.currentTimeMillis()
                dao.addMessage(
                    ChatMessage(UUID.randomUUID().toString(), conversationId, "user", content, now)
                )
                val conversation = dao.getConversation(conversationId)
                if (conversation != null && conversation.title == "Cuộc trò chuyện mới") {
                    dao.saveConversation(conversation.copy(title = content.take(48), updatedAt = now))
                }
                dao.saveGenerationJob(GenerationJob(conversationId, LuaGenerationService.STATUS_QUEUED, null, now))
                val serviceIntent = Intent(getApplication<Application>(), LuaGenerationService::class.java)
                    .putExtra(LuaGenerationService.EXTRA_CONVERSATION_ID, conversationId)
                ContextCompat.startForegroundService(getApplication(), serviceIntent)
            } catch (e: Exception) {
                _error.value = e.message ?: "Không thể bắt đầu tạo mã Lua."
                runCatching {
                    dao.saveGenerationJob(
                        GenerationJob(conversationId, LuaGenerationService.STATUS_FAILED, _error.value, System.currentTimeMillis())
                    )
                }
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun createConversation(projectId: String? = null) {
        val conversation = newConversationRecord(projectId)
        selectedId.value = conversation.id
        dao.saveConversation(conversation)
    }

    private fun newConversationRecord(projectId: String?): Conversation = Conversation(
        id = UUID.randomUUID().toString(),
        title = "Cuộc trò chuyện mới",
        projectId = projectId,
        updatedAt = System.currentTimeMillis()
    )

}
