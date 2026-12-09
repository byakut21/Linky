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

enum class ImageBackendType { A1111, COMFYUI }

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
    val defaultNegativePrompt: String
)
