package app.kurgu.chat.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurgu.chat.creator.CharacterFactory
import app.kurgu.chat.creator.CharacterPresets
import app.kurgu.chat.creator.CharacterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatorState(
    val spec: CharacterSpec = CharacterSpec(),
    val useLlm: Boolean = true,
    val generatePortrait: Boolean = true,
    val busy: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    /** Oluşturma bitince karakter kimliği; ekran bunu görünce kapanır. */
    val createdId: Long? = null
)

class CharacterCreatorViewModel(
    private val factory: CharacterFactory
) : ViewModel() {

    private val _state = MutableStateFlow(CreatorState())
    val state: StateFlow<CreatorState> = _state.asStateFlow()
    private var job: Job? = null

    fun update(transform: (CharacterSpec) -> CharacterSpec) {
        _state.update { it.copy(spec = transform(it.spec), error = null) }
    }

    fun applyPreset(spec: CharacterSpec) = _state.update { it.copy(spec = spec, error = null) }

    fun randomize() = _state.update { it.copy(spec = CharacterPresets.random(it.spec.gender), error = null) }

    fun setUseLlm(value: Boolean) = _state.update { it.copy(useLlm = value) }

    fun setGeneratePortrait(value: Boolean) = _state.update { it.copy(generatePortrait = value) }

    fun cancel() {
        job?.cancel()
    }

    fun create() {
        if (state.value.busy) return
        val snapshot = state.value
        job = viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, status = if (snapshot.useLlm) "Karakter yazılıyor…" else "Karakter kaydediliyor…") }
            val id = try {
                factory.create(snapshot.spec, snapshot.useLlm)
            } catch (e: CancellationException) {
                _state.update { it.copy(busy = false, status = null) }
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(busy = false, status = null, error = e.message ?: "Karakter oluşturulamadı") }
                return@launch
            }

            var portraitError: String? = null
            if (snapshot.generatePortrait) {
                try {
                    factory.generatePortrait(id, snapshot.spec) { s -> _state.update { it.copy(status = "Portre: $s") } }
                } catch (e: CancellationException) {
                    portraitError = "Portre üretimi iptal edildi."
                } catch (e: Throwable) {
                    portraitError = e.message ?: "Portre üretilemedi"
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    status = null,
                    error = portraitError?.let { msg -> "Karakter oluşturuldu ama portre üretilemedi: $msg" },
                    createdId = id
                )
            }
        }
    }
}
