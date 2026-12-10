package app.kurgu.chat.creator

import android.content.Context
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.db.CharacterDao
import app.kurgu.chat.network.GenerationClient
import app.kurgu.chat.network.HordeClient
import app.kurgu.chat.network.OpenAiCompatClient
import app.kurgu.chat.network.isHordeUrl
import app.kurgu.chat.network.requireServerUrl
import app.kurgu.chat.repo.SettingsRepository
import app.kurgu.chat.util.MediaStorage
import app.kurgu.chat.util.SafetyGuard
import app.kurgu.chat.util.json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Kart dosyası olmadan, seçimlerden karakter oluşturur ve portresini uygulamanın
 * görsel altyapısıyla (A1111 / ComfyUI) üretir.
 */
class CharacterFactory(
    appContext: Context,
    private val characterDao: CharacterDao,
    private val settingsRepository: SettingsRepository,
    private val openAiClient: OpenAiCompatClient,
    private val hordeClient: HordeClient,
    private val generationClient: GenerationClient
) {
    private val mediaStorage = MediaStorage(appContext)

    /** Portre ve sohbet içi görseller için İngilizce görünüm tarifi. Her zaman yetişkin vurgusu içerir. */
    fun appearancePrompt(spec: CharacterSpec): String {
        val isWoman = spec.gender == Gender.WOMAN
        val parts = mutableListOf(
            "adult ${spec.gender.prompt}",
            "${spec.safeAge} years old",
            if (isWoman) "mature adult woman" else "mature adult man",
            spec.hairColor.prompt,
            spec.hairStyle.prompt,
            spec.eyeColor.prompt,
            spec.skinTone.prompt,
            spec.bodyType.prompt
        )
        if (isWoman) {
            parts += spec.bust.prompt
            parts += spec.hips.prompt
        }
        return parts.joinToString(", ")
    }

    fun portraitPrompt(spec: CharacterSpec, appearance: String = appearancePrompt(spec)): String =
        listOf(
            "masterpiece, best quality",
            spec.style.prompt,
            "solo, upper body portrait, looking at viewer",
            appearance,
            spec.outfit.prompt,
            spec.extraDetails.trim()
        ).filter { it.isNotBlank() }.joinToString(", ")

    /**
     * Karakteri veritabanına kaydeder. [useLlm] açıksa ve LLM ayarlıysa açıklama/kişilik/açılış
     * mesajını modele yazdırır; aksi halde şablon metin kullanılır.
     */
    suspend fun create(spec: CharacterSpec, useLlm: Boolean): Long {
        val name = spec.name.trim().ifBlank { CharacterPresets.randomName(spec.gender) }
        val fixedSpec = spec.copy(name = name, age = spec.safeAge)

        SafetyGuard.checkCharacterText("$name\n${spec.extraDetails}")?.let { throw IllegalArgumentException(it) }
        SafetyGuard.checkImagePrompt(spec.extraDetails)?.let { throw IllegalArgumentException(it) }

        val template = templateTexts(fixedSpec)
        val texts = if (useLlm) runCatching { llmTexts(fixedSpec) }.getOrNull() ?: template else template

        // LLM çıktısı da aynı güvenlik kontrolünden geçer; sorun varsa şablona dön.
        val finalTexts = if (SafetyGuard.checkCharacterText(texts.joined()) != null) template else texts

        val entity = CharacterEntity(
            name = name,
            description = finalTexts.description,
            personality = finalTexts.personality,
            scenario = finalTexts.scenario,
            firstMes = finalTexts.firstMes,
            mesExample = "",
            tagsJson = json.encodeToString(listOf(fixedSpec.style.label, fixedSpec.personality.label, "oluşturuldu")),
            appearancePrompt = appearancePrompt(fixedSpec)
        )
        return characterDao.insert(entity)
    }

    /** Portreyi üretir ve karaktere bağlar. Eski portre dosyası silinir. */
    suspend fun generatePortrait(characterId: Long, spec: CharacterSpec?, onStatus: suspend (String) -> Unit): String {
        val character = characterDao.getById(characterId) ?: throw IllegalArgumentException("Karakter bulunamadı")
        val config = settingsRepository.loadProviderConfig()
        // Adres boş veya hatalıysa ağ isteğine gitmeden anlaşılır bir hata ver.
        if (config.imageBackendType == ImageBackendType.A1111 || config.imageBackendType == ImageBackendType.COMFYUI) {
            requireServerUrl(config.imageBaseUrl, "Görsel sunucu (A1111/ComfyUI)", "http://192.168.1.20:7860")
        }
        val prompt = if (spec != null) {
            portraitPrompt(spec, character.appearancePrompt.ifBlank { appearancePrompt(spec) })
        } else {
            listOf("masterpiece, best quality, solo, upper body portrait, looking at viewer",
                character.appearancePrompt.ifBlank { "adult woman, 25 years old, ${character.name}" })
                .joinToString(", ")
        }
        SafetyGuard.checkImagePrompt(prompt)?.let { throw IllegalArgumentException(it) }
        val negative = SafetyGuard.withSafetyNegative(config.defaultNegativePrompt)
        val path = generationClient.generateImage(config, prompt, negative, mediaStorage, onStatus)
        if (character.avatarPath.isNotBlank()) mediaStorage.deleteIfOwned(character.avatarPath)
        characterDao.updateAvatar(characterId, path)
        return path
    }

    private data class Texts(val description: String, val personality: String, val scenario: String, val firstMes: String) {
        fun joined() = listOf(description, personality, scenario, firstMes).joinToString("\n")
    }

    private fun templateTexts(spec: CharacterSpec): Texts {
        val isWoman = spec.gender == Gender.WOMAN
        val body = buildString {
            append("${spec.bodyType.label.lowercase()} vücutlu")
            if (isWoman) append(", göğüsleri ${spec.bust.label.lowercase()}, kalçaları ${spec.hips.label.lowercase()}")
        }
        val description = "${spec.name}, ${spec.safeAge} yaşında yetişkin bir ${spec.gender.label.lowercase()}. " +
            "${spec.hairColor.label} ${spec.hairStyle.label.lowercase()} saçları, ${spec.eyeColor.label.lowercase()} gözleri ve " +
            "${spec.skinTone.label.lowercase()} teni var; $body. Genelde ${spec.outfit.label.lowercase()} tarzında giyinir." +
            spec.extraDetails.trim().let { if (it.isBlank()) "" else " $it" }
        val personality = "${spec.personality.label}. (${spec.personality.prompt})"
        val scenario = when (spec.relationship) {
            Relationship.GIRLFRIEND -> "${spec.name} ile {{user}} bir süredir birlikte. Akşam evde baş başalar."
            Relationship.NEW_MATCH -> "${spec.name} ile {{user}} bir uygulamada eşleşti ve ilk kez buluşuyorlar."
            Relationship.NEIGHBOR -> "${spec.name}, {{user}}'ın yeni taşınan komşusu. Kapı önünde karşılaştılar."
            Relationship.COWORKER -> "${spec.name} ile {{user}} aynı ofiste çalışıyor. Mesai bitti, ofiste ikisi kaldı."
            Relationship.FRIEND -> "${spec.name} ile {{user}} uzun zamandır yakın arkadaş; aralarında söylenmemiş bir çekim var."
        }
        val firstMes = when (spec.personality) {
            Personality.SHY -> "*Gözlerini kaçırıp hafifçe kızarır.* M-merhaba… seni gördüğüme sevindim."
            Personality.DOMINANT -> "*Kollarını kavuşturup sana bakar.* Sonunda geldin. Seni bekletmemeni söylemiştim."
            Personality.MYSTERIOUS -> "*Hafifçe gülümser.* Bu akşam bir şeyler farklı… sen de hissediyor musun?"
            Personality.TSUNDERE -> "*Başını çevirir.* Hıh, seni beklediğimi sanma sakın. Sadece… tesadüfen buradaydım."
            Personality.ADVENTUROUS -> "*Heyecanla elini tutar.* Hadi, bugün çılgınca bir şey yapalım!"
            Personality.SWEET -> "*Sıcacık gülümser.* Günün nasıl geçti? Seni özledim."
            Personality.FLIRTY -> "*Göz kırpar.* Hey yakışıklı… bugün beni düşündün mü?"
        }
        return Texts(description, personality, scenario, firstMes)
    }

    /** LLM'den JSON biçiminde karakter metinleri ister. Hata olursa çağıran taraf şablona döner. */
    private suspend fun llmTexts(spec: CharacterSpec): Texts? {
        val config = settingsRepository.loadProviderConfig()
        val horde = isHordeUrl(config.llmBaseUrl)
        if (config.llmBaseUrl.isBlank() || (config.llmModel.isBlank() && !horde)) return null
        // Ücretsiz Horde sırası dakikalar sürebilir; karakter oluşturmayı bekletmemek için şablon kullan.
        if (horde) return null
        val base = templateTexts(spec)
        val request = """
            Aşağıdaki bilgilerle bir rol yapma karakteri yaz. Karakter ${spec.safeAge} yaşında, kurgusal bir YETİŞKİNDİR.
            Ad: ${spec.name}
            Görünüm: ${base.description}
            Kişilik: ${spec.personality.label} (${spec.personality.prompt})
            İlişki: ${spec.relationship.label}
            Sadece şu anahtarlara sahip geçerli bir JSON nesnesi döndür, başka hiçbir şey yazma:
            {"description": "...", "personality": "...", "scenario": "...", "first_mes": "..."}
            Tüm metinler Türkçe olsun. Kullanıcıya {{user}} diye hitap et. first_mes karakterin ilk mesajıdır.
        """.trimIndent()
        val sys = "Sen yetişkinlere yönelik kurgusal karakterler yazan bir yardımcısın. Tüm karakterler 18 yaşından büyüktür."
        val raw = if (horde) {
            hordeClient.generateText(
                baseUrl = config.llmBaseUrl,
                apiKey = config.llmApiKey,
                model = config.llmModel,
                messages = listOf("system" to sys, "user" to request),
                charName = "Yardımcı",
                userName = "Kullanıcı"
            ) { }
        } else openAiClient.streamChat(
            baseUrl = config.llmBaseUrl,
            apiKey = config.llmApiKey,
            model = config.llmModel,
            messages = listOf("system" to sys, "user" to request),
            temperature = 0.8
        ) { }
        val jsonText = raw.substringAfter('{', "").substringBeforeLast('}', "")
        if (jsonText.isBlank()) return null
        val obj = json.parseToJsonElement("{$jsonText}").jsonObject
        fun field(key: String) = obj[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        return Texts(
            description = field("description").ifBlank { base.description },
            personality = field("personality").ifBlank { base.personality },
            scenario = field("scenario").ifBlank { base.scenario },
            firstMes = field("first_mes").ifBlank { base.firstMes }
        )
    }
}
