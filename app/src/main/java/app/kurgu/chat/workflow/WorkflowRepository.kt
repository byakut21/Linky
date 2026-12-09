package app.kurgu.chat.workflow

import android.content.Context
import app.kurgu.chat.data.ProviderConfig
import app.kurgu.chat.data.WorkflowMode
import app.kurgu.chat.util.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random

private const val MAX_SEED = 281_474_976_710_656L // 2^48

class WorkflowRepository(context: Context) {
    private val appContext = context.applicationContext
    private val engine = WorkflowTemplateEngine()

    private val templates: List<WorkflowTemplate> by lazy {
        loadTemplates()
    }

    fun listTemplates(kind: WorkflowKind): List<WorkflowTemplate> {
        return templates.filter { it.meta.kind == kind }
    }

    fun getTemplate(templateId: String): WorkflowTemplate? {
        return templates.firstOrNull { it.id == templateId }
    }

    fun parseOverrideJson(jsonText: String): Map<String, String> {
        if (jsonText.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, String>>(jsonText)
        }.getOrDefault(emptyMap())
    }

    fun encodeOverrideJson(values: Map<String, String>): String {
        return json.encodeToString(values)
    }

    fun buildImageWorkflow(
        config: ProviderConfig,
        positivePrompt: String,
        negativePrompt: String
    ): JsonObject {
        if (config.comfyImageWorkflowMode == WorkflowMode.CUSTOM_JSON) {
            if (config.comfyImageWorkflowJson.isBlank()) {
                throw WorkflowTemplateException("Özel görsel workflow JSON boş. Ayarlardan dosya seçin veya hazır şablona dönün.")
            }
            val element = json.parseToJsonElement(config.comfyImageWorkflowJson) as? JsonObject
                ?: throw WorkflowTemplateException("Özel görsel workflow JSON nesnesi geçerli değil.")
            // Özel workflow'da {{POSITIVE}}, {{NEGATIVE}}, {{SEED}} yer tutucuları varsa doldurulur.
            return engine.patchKnownTokens(element, runtimeValues(positivePrompt, negativePrompt, emptyMap()))
        }

        val template = getTemplate(config.comfyImageTemplateId)
            ?: throw WorkflowTemplateException("Seçili görsel şablonu bulunamadı: ${config.comfyImageTemplateId}")

        val overrides = parseOverrideJson(config.comfyImageTemplateOverridesJson)
        return engine.render(template, overrides, runtimeValues(positivePrompt, negativePrompt, overrides))
    }

    fun buildVideoWorkflow(
        config: ProviderConfig,
        positivePrompt: String,
        negativePrompt: String
    ): JsonObject {
        if (config.comfyVideoWorkflowMode == WorkflowMode.CUSTOM_JSON) {
            if (config.comfyVideoWorkflowJson.isBlank()) {
                throw WorkflowTemplateException("Özel video workflow JSON boş. Ayarlardan dosya seçin veya hazır şablona dönün.")
            }
            val element = json.parseToJsonElement(config.comfyVideoWorkflowJson) as? JsonObject
                ?: throw WorkflowTemplateException("Özel video workflow JSON nesnesi geçerli değil.")
            // Özel workflow'da {{POSITIVE}}, {{NEGATIVE}}, {{SEED}} yer tutucuları varsa doldurulur.
            return engine.patchKnownTokens(element, runtimeValues(positivePrompt, negativePrompt, emptyMap()))
        }

        val template = getTemplate(config.comfyVideoTemplateId)
            ?: throw WorkflowTemplateException("Seçili video şablonu bulunamadı: ${config.comfyVideoTemplateId}")

        val overrides = parseOverrideJson(config.comfyVideoTemplateOverridesJson)
        return engine.render(template, overrides, runtimeValues(positivePrompt, negativePrompt, overrides))
    }

    /**
     * Çalışma anı değerleri. SEED ayarlarda sabitlenmemişse (boş veya -1) her üretimde rastgele seçilir;
     * aksi halde aynı istem hep aynı görseli üretir.
     */
    private fun runtimeValues(
        positivePrompt: String,
        negativePrompt: String,
        overrides: Map<String, String>
    ): Map<String, String> {
        val fixedSeed = overrides["SEED"]?.trim()?.takeIf { it.isNotBlank() && it != "-1" }
        return mapOf(
            "POSITIVE" to positivePrompt,
            "NEGATIVE" to negativePrompt,
            "SEED" to (fixedSeed ?: Random.nextLong(0, MAX_SEED).toString())
        )
    }

    private fun loadTemplates(): List<WorkflowTemplate> {
        val workflowDir = "comfy/workflows"
        val assetNames = appContext.assets.list(workflowDir)?.toList().orEmpty()
        val metaFiles = assetNames.filter { it.endsWith(".meta.json") }

        return metaFiles.mapNotNull { metaFile ->
            val baseName = metaFile.removeSuffix(".meta.json")
            val workflowFile = "$baseName.json"
            if (!assetNames.contains(workflowFile)) return@mapNotNull null

            val metaJson = appContext.assets.open("$workflowDir/$metaFile").bufferedReader().use { it.readText() }
            val workflowJson = appContext.assets.open("$workflowDir/$workflowFile").bufferedReader().use { it.readText() }

            val rawMeta = json.decodeFromString<WorkflowTemplateMetaRaw>(metaJson)
            WorkflowTemplate(
                id = rawMeta.id,
                workflowJson = workflowJson,
                meta = rawMeta.toMeta()
            )
        }
    }
}

@Serializable
private data class WorkflowTemplateMetaRaw(
    val id: String,
    val name: String,
    val kind: String,
    val description: String,
    val tokens: List<WorkflowTokenSpecRaw>,
    @SerialName("recommended_checkpoint") val recommendedCheckpoint: String? = null,
    @SerialName("lora_note") val loraNote: String? = null,
    @SerialName("hardware_note") val hardwareNote: String? = null,
    @SerialName("model_paths") val modelPaths: List<String> = emptyList(),
    val notes: List<String> = emptyList()
) {
    fun toMeta(): WorkflowTemplateMeta {
        val workflowKind = when (kind.lowercase()) {
            "image" -> WorkflowKind.IMAGE
            "video" -> WorkflowKind.VIDEO
            else -> throw WorkflowTemplateException("Bilinmeyen workflow türü: $kind")
        }
        return WorkflowTemplateMeta(
            id = id,
            name = name,
            kind = workflowKind,
            description = description,
            tokens = tokens.map { it.toSpec() },
            recommendedCheckpoint = recommendedCheckpoint,
            loraNote = loraNote,
            hardwareNote = hardwareNote,
            modelPaths = modelPaths,
            notes = notes
        )
    }
}

@Serializable
private data class WorkflowTokenSpecRaw(
    val token: String,
    val type: String,
    val default: JsonPrimitive,
    val description: String
) {
    fun toSpec(): WorkflowTokenSpec {
        val valueType = when (type.lowercase()) {
            "string" -> WorkflowValueType.STRING
            "number" -> WorkflowValueType.NUMBER
            "int" -> WorkflowValueType.INT
            else -> throw WorkflowTemplateException("Token tipi desteklenmiyor: $type")
        }

        val defaultValue = default.content
        return WorkflowTokenSpec(
            token = token,
            type = valueType,
            default = defaultValue,
            description = description
        )
    }
}
