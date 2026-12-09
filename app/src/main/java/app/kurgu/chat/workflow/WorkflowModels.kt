package app.kurgu.chat.workflow

import kotlinx.serialization.Serializable

@Serializable
enum class WorkflowKind {
    IMAGE,
    VIDEO
}

@Serializable
enum class WorkflowValueType {
    STRING,
    NUMBER,
    INT
}

@Serializable
data class WorkflowTokenSpec(
    val token: String,
    val type: WorkflowValueType,
    val default: String,
    val description: String
)

@Serializable
data class WorkflowTemplateMeta(
    val id: String,
    val name: String,
    val kind: WorkflowKind,
    val description: String,
    val tokens: List<WorkflowTokenSpec>,
    val recommendedCheckpoint: String? = null,
    val loraNote: String? = null,
    val hardwareNote: String? = null,
    val modelPaths: List<String> = emptyList(),
    val notes: List<String> = emptyList()
)

data class WorkflowTemplate(
    val id: String,
    val workflowJson: String,
    val meta: WorkflowTemplateMeta
)

class WorkflowTemplateException(message: String) : IllegalStateException(message)
