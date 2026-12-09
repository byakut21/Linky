package app.kurgu.chat.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurgu.chat.data.MessageRole
import app.kurgu.chat.data.UiMessage
import app.kurgu.chat.repo.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatState(
    val title: String = "",
    val messages: List<UiMessage> = emptyList(),
    val inputText: String = "",
    val visualPromptText: String = "",
    val isSending: Boolean = false,
    val generationStatus: String? = null,
    val isGenerating: Boolean = false,
    val error: String? = null
)

class ChatViewModel(
    private val chatId: Long,
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    private var sendJob: Job? = null
    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            chatRepository.observeMessages(chatId).collect { msgs ->
                // Sistem istemi kullanıcıya gösterilmez.
                _state.update { it.copy(messages = msgs.filter { m -> m.role != MessageRole.SYSTEM }) }
            }
        }
        viewModelScope.launch {
            chatRepository.observeChatTitle(chatId).collect { title ->
                _state.update { it.copy(title = title) }
            }
        }
    }

    fun defaultNegativePrompt(): String = chatRepository.defaultNegativePrompt()

    fun updateInput(text: String) {
        _state.update { it.copy(inputText = text) }
    }

    fun updateVisualPrompt(text: String) {
        _state.update { it.copy(visualPromptText = text) }
    }

    fun sendMessage() {
        val content = state.value.inputText.trim()
        if (content.isBlank() || state.value.isSending) return
        _state.update { it.copy(isSending = true, inputText = "", error = null) }
        sendJob = viewModelScope.launch {
            runStreaming { chatRepository.sendUserMessageStreaming(chatId, content) }
        }
    }

    fun regenerateLastReply() {
        if (state.value.isSending) return
        _state.update { it.copy(isSending = true, error = null) }
        sendJob = viewModelScope.launch {
            runStreaming { chatRepository.regenerateLastReply(chatId) }
        }
    }

    fun stopStreaming() {
        sendJob?.cancel()
    }

    private suspend fun runStreaming(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            // Kullanıcı durdurdu; kısmi yanıt korunur.
        } catch (e: Throwable) {
            _state.update { it.copy(error = e.message ?: "Mesaj gönderilemedi") }
        } finally {
            _state.update { it.copy(isSending = false) }
        }
    }

    fun renameChat(newName: String) {
        viewModelScope.launch {
            runCatching { chatRepository.renameChat(chatId, newName) }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "Sohbet adı değiştirilemedi") } }
        }
    }

    fun deleteChat(onDeleted: () -> Unit) {
        viewModelScope.launch {
            runCatching { chatRepository.deleteChat(chatId) }
                .onSuccess { onDeleted() }
                .onFailure { _state.update { s -> s.copy(error = it.message ?: "Sohbet silinemedi") } }
        }
    }

    fun generateImage(prompt: String, negativePrompt: String) =
        launchGeneration("Görsel", prompt, negativePrompt) { p, n, onStatus ->
            chatRepository.generateImage(chatId, p, n, onStatus)
        }

    fun generateVideo(prompt: String, negativePrompt: String) =
        launchGeneration("Video", prompt, negativePrompt) { p, n, onStatus ->
            chatRepository.generateVideo(chatId, p, n, onStatus)
        }

    private fun launchGeneration(
        label: String,
        promptOverride: String,
        negativePrompt: String,
        action: suspend (String, String, suspend (String) -> Unit) -> String
    ) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _state.update { it.copy(generationStatus = "$label üretimi başlatılıyor", isGenerating = true, error = null) }
            try {
                action(resolvePrompt(promptOverride), negativePrompt.trim()) { status ->
                    _state.update { s -> s.copy(generationStatus = status) }
                }
                _state.update { it.copy(generationStatus = "$label üretimi tamamlandı", isGenerating = false) }
            } catch (e: CancellationException) {
                _state.update { it.copy(generationStatus = "Üretim iptal edildi", isGenerating = false) }
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "$label üretilemedi", generationStatus = null, isGenerating = false) }
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
    }

    fun clearStatus() {
        _state.update { it.copy(generationStatus = null, error = null) }
    }

    private fun resolvePrompt(promptOverride: String): String =
        promptOverride.trim()
            .ifBlank { state.value.visualPromptText.trim() }
            .ifBlank { state.value.inputText.trim() }
            .ifBlank { "cinematic scene" }
}
