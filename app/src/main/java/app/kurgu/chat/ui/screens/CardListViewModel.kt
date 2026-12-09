package app.kurgu.chat.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.repo.CardRepository
import app.kurgu.chat.repo.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CardListState(
    val cards: List<CharacterEntity> = emptyList(),
    val message: String? = null
)

class CardListViewModel(
    private val cardRepository: CardRepository,
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _state = MutableStateFlow(CardListState())
    val state: StateFlow<CardListState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            cardRepository.observeCharacters().collect { list ->
                _state.update { it.copy(cards = list) }
            }
        }
    }

    fun importCard(bytes: ByteArray) {
        viewModelScope.launch {
            runCatching { cardRepository.importFromBytes(bytes) }
                .onSuccess { _state.update { it.copy(message = "Kart içe aktarıldı") } }
                .onFailure { e -> _state.update { it.copy(message = "Kart içe aktarılamadı: ${e.message ?: "bilinmeyen hata"}") } }
        }
    }

    fun deleteCharacter(id: Long) {
        viewModelScope.launch {
            runCatching { cardRepository.deleteCharacter(id) }
                .onFailure { e -> _state.update { it.copy(message = e.message ?: "Silinemedi") } }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun openChat(characterId: Long, newChat: Boolean, onOpened: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching {
                if (newChat) chatRepository.createChatForCharacter(characterId)
                else chatRepository.openOrCreateChat(characterId)
            }.onSuccess(onOpened)
                .onFailure { e -> _state.update { it.copy(message = e.message ?: "Sohbet açılamadı") } }
        }
    }
}
