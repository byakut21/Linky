package app.kurgu.chat.data

import kotlinx.serialization.Serializable

@Serializable
enum class MessageRole { SYSTEM, USER, ASSISTANT }

@Serializable
enum class AttachmentType { IMAGE, VIDEO }

@Serializable
data class Attachment(
    val type: AttachmentType,
    val localPath: String,
    val mimeType: String
)

data class UiMessage(
    val id: Long,
    val chatId: Long,
    val role: MessageRole,
    val content: String,
    val createdAt: Long,
    val attachments: List<Attachment> = emptyList(),
    val isStreaming: Boolean = false
)

enum class ImageBackendType { A1111, COMFYUI, VENICE, HORDE }

/** Bilinen bulut sağlayıcıları (OpenAI uyumlu). */
object CloudProviders {
    const val VENICE_BASE_URL = "https://api.venice.ai/api/v1"
    const val VENICE_DEFAULT_CHAT_MODEL = "venice-uncensored-role-play"
    const val VENICE_DEFAULT_IMAGE_MODEL = "lustify-sdxl"
    const val OPENROUTER_BASE_URL = "https://openrouter.ai/api/v1"
    /** AI Horde: ücretsiz, gönüllü ağ. Anahtarsız (anonim) da çalışır. */
    const val HORDE_BASE_URL = "https://aihorde.net/api/v2"
    const val HORDE_ANON_KEY = "0000000000"
}

enum class WorkflowMode { TEMPLATE, CUSTOM_JSON }

data class ProviderConfig(
    val llmBaseUrl: String,
    val llmApiKey: String,
    val llmModel: String,
    val imageBackendType: ImageBackendType,
    val imageBaseUrl: String,
    val comfyImageWorkflowJson: String,
    val comfyVideoWorkflowJson: String,
    val comfyImageWorkflowMode: WorkflowMode,
    val comfyVideoWorkflowMode: WorkflowMode,
    val comfyImageTemplateId: String,
    val comfyVideoTemplateId: String,
    val comfyImageTemplateOverridesJson: String,
    val comfyVideoTemplateOverridesJson: String,
    val defaultNegativePrompt: String,
    /** Bulut görsel servisi (Venice) API anahtarı; boşsa LLM anahtarı denenir. */
    val imageApiKey: String = "",
    /** Bulut görsel modeli (ör. lustify-sdxl). */
    val imageModel: String = ""
)
