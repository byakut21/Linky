package app.kurgu.chat.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurgu.chat.creator.CharacterFactory
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.network.ServerUrlException
import app.kurgu.chat.repo.CardRepository
import app.kurgu.chat.repo.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CardListState(
    val cards: List<CharacterEntity> = emptyList(),
    val message: String? = null,
    /** Portresi üretilmekte olan karakter kimliği. */
    val portraitBusyId: Long? = null,
    /** Mesaj Ayarlar'a yönlendirme gerektiriyorsa true (ör. sunucu adresi eksik/hatalı). */
    val messageNeedsSettings: Boolean = false
)

class CardListViewModel(
    private val cardRepository: CardRepository,
    private val chatRepository: ChatRepository,
    private val characterFactory: CharacterFactory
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

    fun generatePortrait(id: Long) {
        if (state.value.portraitBusyId != null) return
        _state.update { it.copy(portraitBusyId = id) }
        viewModelScope.launch {
            runCatching { characterFactory.generatePortrait(id, spec = null) { } }
                .onSuccess { _state.update { it.copy(message = "Portre üretildi") } }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            message = "Portre üretilemedi: ${e.message ?: "bilinmeyen hata"}",
                            messageNeedsSettings = e is ServerUrlException
                        )
                    }
                }
            _state.update { it.copy(portraitBusyId = null) }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null, messageNeedsSettings = false) }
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
