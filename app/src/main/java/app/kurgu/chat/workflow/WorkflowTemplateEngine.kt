package app.kurgu.chat.workflow

import app.kurgu.chat.util.json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class WorkflowTemplateEngine {

    fun render(
        template: WorkflowTemplate,
        overrideValues: Map<String, String>,
        runtimeValues: Map<String, String>
    ): JsonObject {
        val specs = template.meta.tokens.associateBy { it.token }

        val mergedValues = mutableMapOf<String, String>()
        template.meta.tokens.forEach { mergedValues[it.token] = it.default }
        mergedValues.putAll(overrideValues.filterValues { it.isNotBlank() })
        mergedValues.putAll(runtimeValues.filterValues { it.isNotBlank() })

        specs.keys.forEach { token ->
            if (mergedValues[token].isNullOrBlank()) {
                throw WorkflowTemplateException("${template.meta.name} şablonunda '${token}' değeri eksik.")
            }
        }

        val jsonRoot = json.parseToJsonElement(template.workflowJson)
        if (jsonRoot !is JsonObject) {
            throw WorkflowTemplateException("${template.meta.name} şablonu JSON nesnesi olmalıdır.")
        }

        return patchElement(jsonRoot, specs, mergedValues) as JsonObject
    }

    /**
     * Özel (kullanıcı) workflow için: yalnızca bilinen token'ları string olarak doldurur,
     * diğer her şeye dokunmaz. SEED sayı olarak yazılır.
     */
    fun patchKnownTokens(root: JsonObject, values: Map<String, String>): JsonObject {
        fun walk(element: JsonElement): JsonElement = when (element) {
            is JsonObject -> JsonObject(element.mapValues { (_, v) -> walk(v) })
            is JsonArray -> JsonArray(element.map { walk(it) })
            is JsonPrimitive -> {
                val token = if (element.isString) parseToken(element.content) else null
                val value = token?.let { values[it] }
                when {
                    value == null -> element
                    token == "SEED" -> value.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(value)
                    else -> JsonPrimitive(value)
                }
            }
            else -> element
        }
        return walk(root) as JsonObject
    }

    private fun patchElement(
        element: JsonElement,
        specs: Map<String, WorkflowTokenSpec>,
        values: Map<String, String>
    ): JsonElement {
        return when (element) {
            is JsonObject -> JsonObject(element.mapValues { (_, value) -> patchElement(value, specs, values) })
            is JsonArray -> JsonArray(element.map { patchElement(it, specs, values) })
            is JsonPrimitive -> {
                val token = if (element.isString) parseToken(element.content) else null
                if (token != null) {
                    val spec = specs[token]
                        ?: throw WorkflowTemplateException("Şablonda tanımsız token bulundu: {{${token}}}")
                    val rawValue = values[token]
                        ?: throw WorkflowTemplateException("Token değeri bulunamadı: {{${token}}}")
                    convertByType(spec, rawValue)
                } else {
                    element
                }
            }
            else -> element
        }
    }

    private fun parseToken(value: String): String? {
        if (!value.startsWith("{{") || !value.endsWith("}}")) return null
        val inner = value.removePrefix("{{").removeSuffix("}}").trim()
        return inner.ifBlank { null }
    }

    private fun convertByType(spec: WorkflowTokenSpec, value: String): JsonPrimitive {
        return when (spec.type) {
            WorkflowValueType.STRING -> JsonPrimitive(value)
            WorkflowValueType.INT -> {
                val intValue = value.toLongOrNull()
                    ?: throw WorkflowTemplateException("'${spec.token}' için tam sayı bekleniyor. Girilen değer: '$value'")
                JsonPrimitive(intValue)
            }
            WorkflowValueType.NUMBER -> {
                val numberValue = value.toDoubleOrNull()
                    ?: throw WorkflowTemplateException("'${spec.token}' için sayı bekleniyor. Girilen değer: '$value'")
                JsonPrimitive(numberValue)
            }
        }
    }
}
