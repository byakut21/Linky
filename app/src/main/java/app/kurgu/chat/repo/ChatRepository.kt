package app.kurgu.chat.repo

import android.content.Context
import app.kurgu.chat.data.Attachment
import app.kurgu.chat.data.AttachmentType
import app.kurgu.chat.data.ChatEntity
import app.kurgu.chat.data.MessageEntity
import app.kurgu.chat.data.MessageRole
import app.kurgu.chat.data.UiMessage
import app.kurgu.chat.db.CharacterDao
import app.kurgu.chat.db.ChatDao
import app.kurgu.chat.db.MessageDao
import app.kurgu.chat.network.GenerationClient
import app.kurgu.chat.network.HordeClient
import app.kurgu.chat.network.OpenAiCompatClient
import app.kurgu.chat.network.isHordeUrl
import app.kurgu.chat.util.MediaStorage
import app.kurgu.chat.util.PromptBuilder
import app.kurgu.chat.util.SafetyGuard
import app.kurgu.chat.util.json
import app.kurgu.chat.util.toJsonString
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString

class ChatRepository(
    private val chatDao: ChatDao,
    private val messageDao: MessageDao,
    private val characterDao: CharacterDao,
    private val settingsRepository: SettingsRepository,
    private val openAiClient: OpenAiCompatClient,
    private val hordeClient: HordeClient,
    private val generationClient: GenerationClient,
    appContext: Context
) {
    private val mediaStorage = MediaStorage(appContext)

    fun observeMessages(chatId: Long): Flow<List<UiMessage>> {
        return messageDao.observeForChat(chatId).map { list ->
            list.mapNotNull { entity ->
                val role = runCatching { MessageRole.valueOf(entity.role) }.getOrNull() ?: return@mapNotNull null
                UiMessage(
                    id = entity.id,
                    chatId = entity.chatId,
                    role = role,
                    content = entity.content,
                    createdAt = entity.createdAt,
                    attachments = parseAttachments(entity.attachmentsJson)
                )
            }
        }
    }

    fun observeChatTitle(chatId: Long): Flow<String> =
        chatDao.observeById(chatId).map { it?.title ?: "Sohbet" }

    fun observeChatsForCharacter(characterId: Long): Flow<List<ChatEntity>> =
        chatDao.observeForCharacter(characterId)

    fun defaultNegativePrompt(): String = settingsRepository.loadProviderConfig().defaultNegativePrompt

    /** Karakterin en son sohbetini açar; yoksa yenisini oluşturur. */
    suspend fun openOrCreateChat(characterId: Long): Long =
        chatDao.getLatestForCharacter(characterId)?.id ?: createChatForCharacter(characterId)

    suspend fun createChatForCharacter(characterId: Long): Long {
        val character = characterDao.getById(characterId)
            ?: throw IllegalArgumentException("Karakter bulunamadı")
        val chatId = chatDao.insert(
            ChatEntity(
                characterId = characterId,
                title = character.name
            )
        )

        if (character.firstMes.isNotBlank()) {
            messageDao.insert(
                MessageEntity(
                    chatId = chatId,
                    role = MessageRole.ASSISTANT.name,
                    content = PromptBuilder.applyMacros(character.firstMes, character.name, USER_NAME),
                    attachmentsJson = "[]"
                )
            )
        }
        return chatId
    }

    suspend fun renameChat(chatId: Long, newName: String) {
        val chat = chatDao.getById(chatId) ?: return
        chatDao.update(chat.copy(title = newName, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteChat(chatId: Long) {
        // Sohbete ait üretilmiş görsel/video dosyalarını da sil.
        messageDao.attachmentsForChat(chatId)
            .flatMap { parseAttachments(it) }
            .forEach { mediaStorage.deleteIfOwned(it.localPath) }
        chatDao.deleteById(chatId)
    }

    suspend fun sendUserMessageStreaming(chatId: Long, content: String) {
        messageDao.insert(
            MessageEntity(
                chatId = chatId,
                role = MessageRole.USER.name,
                content = content,
                attachmentsJson = "[]"
            )
        )
        chatDao.touch(chatId, System.currentTimeMillis())
        streamAssistantReply(chatId)
    }

    /** Son karakter yanıtını silip yeniden üretir. */
    suspend fun regenerateLastReply(chatId: Long) {
        val last = messageDao.getForChat(chatId).lastOrNull() ?: return
        if (last.role == MessageRole.ASSISTANT.name && last.attachmentsJson == "[]") {
            messageDao.deleteById(last.id)
        }
        streamAssistantReply(chatId)
    }

    private suspend fun streamAssistantReply(chatId: Long) {
        val chat = chatDao.getById(chatId) ?: throw IllegalArgumentException("Sohbet bulunamadı")
        val character = characterDao.getById(chat.characterId)
            ?: throw IllegalArgumentException("Karakter bulunamadı")

        val settings = settingsRepository.loadProviderConfig()
        val horde = isHordeUrl(settings.llmBaseUrl)
        if (settings.llmBaseUrl.isBlank() || (settings.llmModel.isBlank() && !horde)) {
            throw IllegalStateException("LLM ayarları eksik. Ayarlar ekranından base URL ve model adı girin.")
        }

        // Geçmiş: sistem istemi her seferinde karakter kartından yeniden kurulur;
        // görsel/video bildirim mesajları ve eski SYSTEM kayıtları modele gönderilmez.
        val history = messageDao.getForChat(chatId)
            .filter { it.role != MessageRole.SYSTEM.name && it.attachmentsJson == "[]" && it.content.isNotBlank() }
            .map { it.role.lowercase() to it.content }

        val prepared = listOf("system" to PromptBuilder.buildSystemPrompt(character, USER_NAME)) +
            trimHistory(history, MAX_HISTORY_CHARS)

        val assistantMessageId = messageDao.insert(
            MessageEntity(
                chatId = chatId,
                role = MessageRole.ASSISTANT.name,
                content = "",
                attachmentsJson = "[]"
            )
        )

        val full = StringBuilder()
        var lastWrite = 0L
        try {
            if (horde) {
                // Horde akış desteklemez: sıra bilgisini geçici olarak mesajda göster, sonuç gelince değiştir.
                val reply = hordeClient.generateText(
                    baseUrl = settings.llmBaseUrl,
                    apiKey = settings.llmApiKey,
                    model = settings.llmModel,
                    messages = prepared,
                    charName = character.name,
                    userName = USER_NAME
                ) { status -> messageDao.updateContent(assistantMessageId, "⏳ $status") }
                full.append(reply)
            } else openAiClient.streamChat(
                baseUrl = settings.llmBaseUrl,
                apiKey = settings.llmApiKey,
                model = settings.llmModel,
                messages = prepared
            ) { delta ->
                full.append(delta)
                // Her token'da DB yazmak yerine ~80 ms'de bir güncelle.
                val now = System.currentTimeMillis()
                if (now - lastWrite > 80) {
                    lastWrite = now
                    messageDao.updateContent(assistantMessageId, full.toString())
                }
            }
            withContext(NonCancellable) {
                messageDao.updateContent(assistantMessageId, full.toString().ifBlank { "(Boş yanıt)" })
                chatDao.touch(chatId, System.currentTimeMillis())
            }
        } catch (e: Throwable) {
            // İptal veya hata: kısmi yanıtı koru, hiç metin yoksa boş mesajı sil.
            withContext(NonCancellable) {
                if (full.isBlank()) messageDao.deleteById(assistantMessageId)
                else messageDao.updateContent(assistantMessageId, full.toString())
            }
            throw e
        }
    }

    suspend fun generateImage(
        chatId: Long,
        prompt: String,
        negativePrompt: String,
        onStatus: suspend (String) -> Unit
    ): String {
        SafetyGuard.checkImagePrompt(prompt)?.let { throw IllegalArgumentException(it) }
        val config = settingsRepository.loadProviderConfig()
        val negative = SafetyGuard.withSafetyNegative(negativePrompt.ifBlank { config.defaultNegativePrompt })
        val fullPrompt = withCharacterAppearance(chatId, prompt)
        val localPath = generationClient.generateImage(config, fullPrompt, negative, mediaStorage, onStatus)
        val mime = when (localPath.substringAfterLast('.', "png").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "image/png"
        }
        insertMediaMessage(chatId, "Görsel üretildi: $prompt", Attachment(AttachmentType.IMAGE, localPath, mime))
        return localPath
    }

    suspend fun generateVideo(
        chatId: Long,
        prompt: String,
        negativePrompt: String,
        onStatus: suspend (String) -> Unit
    ): String {
        SafetyGuard.checkImagePrompt(prompt)?.let { throw IllegalArgumentException(it) }
        val config = settingsRepository.loadProviderConfig()
        val negative = SafetyGuard.withSafetyNegative(negativePrompt.ifBlank { config.defaultNegativePrompt })
        val fullPrompt = withCharacterAppearance(chatId, prompt)
        val localPath = generationClient.generateVideoWithComfy(config, fullPrompt, negative, mediaStorage, onStatus)
        val mime = if (localPath.lowercase().endsWith(".webm")) "video/webm" else "video/mp4"
        insertMediaMessage(chatId, "Video üretildi: $prompt", Attachment(AttachmentType.VIDEO, localPath, mime))
        return localPath
    }

    /** Sohbetin karakterinin görünüm tarifi varsa isteme ekler; böylece görseller karaktere benzer. */
    private suspend fun withCharacterAppearance(chatId: Long, prompt: String): String {
        val chat = chatDao.getById(chatId) ?: return prompt
        val appearance = characterDao.getById(chat.characterId)?.appearancePrompt.orEmpty()
        return if (appearance.isBlank()) prompt else "$prompt, $appearance"
    }

    private suspend fun insertMediaMessage(chatId: Long, text: String, attachment: Attachment) {
        messageDao.insert(
            MessageEntity(
                chatId = chatId,
                role = MessageRole.ASSISTANT.name,
                content = text,
                attachmentsJson = listOf(attachment).toJsonString()
            )
        )
        chatDao.touch(chatId, System.currentTimeMillis())
    }

    private fun parseAttachments(raw: String): List<Attachment> =
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<Attachment>>(raw) }.getOrDefault(emptyList())

    /** Bağlam penceresini aşmamak için en yeni mesajlardan geriye doğru karakter bütçesi kadar alır. */
    private fun trimHistory(history: List<Pair<String, String>>, maxChars: Int): List<Pair<String, String>> {
        var total = 0
        val kept = ArrayDeque<Pair<String, String>>()
        for (msg in history.asReversed()) {
            total += msg.second.length
            if (total > maxChars && kept.isNotEmpty()) break
            kept.addFirst(msg)
        }
        return kept.toList()
    }

    private companion object {
        const val USER_NAME = "Kullanıcı"
        // Kabaca ~6-8k token. Modelin bağlam boyutuna göre ileride ayarlardan yapılandırılabilir.
        const val MAX_HISTORY_CHARS = 24_000
    }
}
