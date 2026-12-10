package app.kurgu.chat.network

import app.kurgu.chat.util.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class OpenAiCompatClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // Yerel modeller ilk token'ı geç üretebilir; akış sırasında satırlar arası azami bekleme.
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    suspend fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>,
        temperature: Double = 0.9,
        onDelta: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("stream", JsonPrimitive(true))
            put("messages", buildJsonArray {
                messages.forEach { (role, content) ->
                    add(buildJsonObject {
                        put("role", JsonPrimitive(role))
                        put("content", JsonPrimitive(content))
                    })
                }
            })
            put("temperature", JsonPrimitive(temperature))
            if (baseUrl.contains("venice.ai")) {
                // Venice'in kendi varsayılan sistem istemini kapat; karakter istemimiz geçerli olsun.
                put("venice_parameters", buildJsonObject {
                    put("include_venice_system_prompt", JsonPrimitive(false))
                })
            }
        }

        val requestBuilder = Request.Builder()
            .url(openAiEndpoint(baseUrl, "/chat/completions"))
            .post(payload.toString().toRequestBody("application/json".toMediaType()))

        if (apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer $apiKey")
        }

        val sb = StringBuilder()
        client.newCall(requestBuilder.build()).await().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty().take(500)
                throw IllegalStateException("LLM isteği başarısız: ${response.code} $body")
            }

            val source = response.body?.source() ?: throw IllegalStateException("Boş yanıt alındı")

            while (!source.exhausted()) {
                coroutineContext.ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break

                // Yalnızca JSON ayrıştırma hataları yutulur; iptal ve onDelta hataları yukarı iletilir.
                val content = runCatching {
                    json.parseToJsonElement(data).jsonObject["choices"]?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("delta")?.jsonObject
                        ?.get("content")?.jsonPrimitive?.contentOrNull
                }.getOrNull()

                if (!content.isNullOrEmpty()) {
                    sb.append(content)
                    onDelta(content)
                }
            }
        }

        sb.toString()
    }
}
