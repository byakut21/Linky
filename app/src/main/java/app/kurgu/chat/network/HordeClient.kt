package app.kurgu.chat.network

import app.kurgu.chat.data.CloudProviders
import app.kurgu.chat.util.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

fun isHordeUrl(url: String): Boolean = url.contains("aihorde.net") || url.contains("stablehorde.net")

/**
 * AI Horde (aihorde.net): gönüllülerin çalıştırdığı ücretsiz, ödeme gerektirmeyen dağıtık ağ.
 * Anonim anahtarla (0000000000) da çalışır ama sıra daha uzundur; aihorde.net/register ile
 * ücretsiz anahtar alınırsa öncelik artar. İşler sıraya alınır, sonuç gelene kadar yoklanır.
 */
class HordeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json".toMediaType()

    private fun base(url: String) = url.trim().trimEnd('/').ifBlank { CloudProviders.HORDE_BASE_URL }
        .let { if (it.endsWith("/api/v2")) it else CloudProviders.HORDE_BASE_URL }

    private fun key(apiKey: String) = apiKey.trim().ifBlank { CloudProviders.HORDE_ANON_KEY }

    private fun Request.Builder.hordeHeaders(apiKey: String) = this
        .header("apikey", key(apiKey))
        .header("Client-Agent", CLIENT_AGENT)

    /**
     * Sohbet geçmişini düz metin istemine çevirip Horde metin modellerine gönderir.
     * [messages]: (rol, içerik) çiftleri; rol "system" / "user" / "assistant".
     */
    suspend fun generateText(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>,
        charName: String,
        userName: String,
        onStatus: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val prompt = buildPrompt(messages, charName, userName)
        val chosen = if (model.isNotBlank()) listOf(model) else bestTextModels(base(baseUrl), apiKey)
        val body = buildJsonObject {
            put("prompt", JsonPrimitive(prompt))
            put("params", buildJsonObject {
                put("n", JsonPrimitive(1))
                put("max_context_length", JsonPrimitive(MAX_CONTEXT_TOKENS))
                put("max_length", JsonPrimitive(MAX_REPLY_TOKENS))
                put("temperature", JsonPrimitive(0.75))
                put("top_p", JsonPrimitive(0.92))
                put("rep_pen", JsonPrimitive(1.08))
                put("stop_sequence", buildJsonArray {
                    add(JsonPrimitive("\n$userName:"))
                    add(JsonPrimitive("\n$charName:"))
                })
            })
            if (chosen.isNotEmpty()) put("models", buildJsonArray { chosen.forEach { add(JsonPrimitive(it)) } })
        }
        val root = base(baseUrl)
        val id = submit("$root/generate/text/async", apiKey, body)
        try {
            while (true) {
                coroutineContext.ensureActive()
                delay(POLL_MS)
                val status = getJson("$root/generate/text/status/$id", apiKey)
                if (status["faulted"]?.jsonPrimitive?.booleanOrNull == true) {
                    throw IllegalStateException("AI Horde işi başarısız oldu. Tekrar dene.")
                }
                if (status["done"]?.jsonPrimitive?.booleanOrNull == true) {
                    val text = status["generations"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                    return@withContext cleanReply(text, charName, userName)
                }
                if (status["is_possible"]?.jsonPrimitive?.booleanOrNull == false) {
                    throw IllegalStateException("Şu an bu isteği yapabilecek gönüllü sunucu yok. Model alanını boş bırakıp tekrar dene.")
                }
                onStatus(queueText(status))
            }
            ""
        } catch (e: Throwable) {
            cancelQuietly("$root/generate/text/status/$id", apiKey)
            throw e
        }
    }

    /** Görsel üretir ve resim baytlarını (webp) döndürür. */
    suspend fun generateImage(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        negativePrompt: String,
        onStatus: suspend (String) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val fullPrompt = if (negativePrompt.isBlank()) prompt else "$prompt ### $negativePrompt"
        val body = buildJsonObject {
            put("prompt", JsonPrimitive(fullPrompt.take(4500)))
            put("params", buildJsonObject {
                put("sampler_name", JsonPrimitive("k_euler_a"))
                put("cfg_scale", JsonPrimitive(7))
                put("steps", JsonPrimitive(20))
                // Kudos'suz (ücretsiz) istekler için sınır 576x576 piksel alanı; 448x640 portre bu sınırın altında.
                put("width", JsonPrimitive(448))
                put("height", JsonPrimitive(640))
                put("karras", JsonPrimitive(true))
                put("n", JsonPrimitive(1))
            })
            // Sınırı yine aşarsa sunucu ayarları kendisi düşürsün; hata vermesin.
            put("allow_downgrade", JsonPrimitive(true))
            put("nsfw", JsonPrimitive(true))
            put("censor_nsfw", JsonPrimitive(false))
            put("r2", JsonPrimitive(false))
            put("shared", JsonPrimitive(false))
            if (model.isNotBlank()) put("models", buildJsonArray { add(JsonPrimitive(model)) })
        }
        val root = base(baseUrl)
        val id = submit("$root/generate/async", apiKey, body)
        try {
            while (true) {
                coroutineContext.ensureActive()
                delay(POLL_MS)
                val check = getJson("$root/generate/check/$id", apiKey)
                if (check["faulted"]?.jsonPrimitive?.booleanOrNull == true) {
                    throw IllegalStateException("AI Horde görsel işi başarısız oldu. Tekrar dene.")
                }
                if (check["is_possible"]?.jsonPrimitive?.booleanOrNull == false) {
                    throw IllegalStateException("Şu an bu modeli çalıştıran gönüllü sunucu yok. Görsel modeli alanını boş bırak.")
                }
                if (check["done"]?.jsonPrimitive?.booleanOrNull == true) break
                onStatus(queueText(check))
            }
            onStatus("Görsel indiriliyor")
            val status = getJson("$root/generate/status/$id", apiKey)
            val gen = status["generations"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: throw IllegalStateException("AI Horde görsel döndürmedi")
            if (gen["censored"]?.jsonPrimitive?.booleanOrNull == true) {
                throw IllegalStateException("Görsel gönüllü sunucu tarafından sansürlendi; tekrar dene.")
            }
            val img = gen["img"]?.jsonPrimitive?.contentOrNull ?: throw IllegalStateException("Görsel verisi yok")
            if (img.startsWith("http")) {
                client.newCall(Request.Builder().url(img).get().build()).await().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Görsel indirilemedi: ${resp.code}")
                    resp.body?.bytes() ?: throw IllegalStateException("Görsel boş")
                }
            } else {
                img.decodeBase64()?.toByteArray() ?: throw IllegalStateException("Görsel çözümlenemedi")
            }
        } catch (e: Throwable) {
            cancelQuietly("$root/generate/status/$id", apiKey)
            throw e
        }
    }

    @Volatile private var cachedModels: Pair<Long, List<String>>? = null

    /**
     * Çevrimiçi metin modelleri arasından en büyüklerini seçer (ör. 70B > 24B > 12B > 8B).
     * Çok uzun kuyruğu olanlar elenir. Küçük modeller Türkçede çok zayıf olduğu için 7B altı kullanılmaz.
     */
    private suspend fun bestTextModels(root: String, apiKey: String): List<String> {
        cachedModels?.let { (time, list) -> if (System.currentTimeMillis() - time < 5 * 60_000) return list }
        val all = runCatching { getArray("$root/status/models?type=text", apiKey) }.getOrNull() ?: return emptyList()
        data class M(val name: String, val size: Double, val eta: Int)
        val sizeRe = Regex("""(\d+(?:\.\d+)?)\s*[bB]\b""")
        val models = all.mapNotNull { el ->
            val o = el.jsonObject
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val count = o["count"]?.jsonPrimitive?.intOrNull ?: 0
            if (count <= 0) return@mapNotNull null
            val size = sizeRe.findAll(name).mapNotNull { it.groupValues[1].toDoubleOrNull() }.maxOrNull() ?: 0.0
            val eta = o["eta"]?.jsonPrimitive?.intOrNull ?: 0
            M(name, size, eta)
        }
        val usable = models.filter { it.size >= 7.0 && it.eta <= 240 }.ifEmpty { models.filter { it.size >= 7.0 } }
        val picked = usable.sortedByDescending { it.size }.take(3).map { it.name }
        cachedModels = System.currentTimeMillis() to picked
        return picked
    }

    /** Bağlantı testi: ağ ayakta mı ve kaç metin/görsel modeli çevrimiçi. */
    suspend fun testConnection(baseUrl: String, apiKey: String): String = withContext(Dispatchers.IO) {
        val root = base(baseUrl)
        val textCount = runCatching { getArray("$root/status/models?type=text", apiKey).size }.getOrDefault(-1)
        if (textCount < 0) return@withContext "AI Horde'a bağlanılamadı. İnternet bağlantını kontrol et."
        val imageCount = runCatching { getArray("$root/status/models?type=image", apiKey).size }.getOrDefault(0)
        val who = if (apiKey.isBlank() || apiKey.trim() == CloudProviders.HORDE_ANON_KEY) "anonim (sıra daha uzun)" else "kendi anahtarınla"
        "✓ AI Horde bağlandı, $who. Çevrimiçi: $textCount metin, $imageCount görsel modeli."
    }

    private suspend fun submit(url: String, apiKey: String, body: JsonObject): String {
        val req = Request.Builder().url(url).hordeHeaders(apiKey)
            .post(body.toString().toRequestBody(jsonType)).build()
        val text = client.newCall(req).await().use { resp ->
            val t = resp.body?.string().orEmpty()
            when {
                resp.code == 401 -> throw ServerUrlException("AI Horde anahtarı geçersiz. Ayarlar'dan kontrol et ya da boş bırak.")
                resp.code == 403 -> throw IllegalStateException("AI Horde isteği reddetti: ${errorMessage(t)}")
                resp.code == 429 -> throw IllegalStateException("Çok fazla istek. Biraz bekleyip tekrar dene.")
                !resp.isSuccessful -> throw IllegalStateException("AI Horde hatası ${resp.code}: ${errorMessage(t)}")
            }
            t
        }
        return json.parseToJsonElement(text).jsonObject["id"]?.jsonPrimitive?.contentOrNull
            ?: throw IllegalStateException("AI Horde iş kimliği döndürmedi")
    }

    private suspend fun getJson(url: String, apiKey: String): JsonObject {
        val req = Request.Builder().url(url).hordeHeaders(apiKey).get().build()
        val text = client.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("AI Horde durum hatası: ${resp.code}")
            resp.body?.string().orEmpty()
        }
        return json.parseToJsonElement(text).jsonObject
    }

    private suspend fun getArray(url: String, apiKey: String) =
        client.newCall(Request.Builder().url(url).hordeHeaders(apiKey).get().build()).await().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("${resp.code}")
            json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
        }

    private suspend fun cancelQuietly(url: String, apiKey: String) {
        withContext(kotlinx.coroutines.NonCancellable) {
            runCatching {
                client.newCall(Request.Builder().url(url).hordeHeaders(apiKey).delete().build()).await().close()
            }
        }
    }

    private fun queueText(status: JsonObject): String {
        val pos = status["queue_position"]?.jsonPrimitive?.intOrNull ?: 0
        val wait = status["wait_time"]?.jsonPrimitive?.intOrNull ?: 0
        val processing = (status["processing"]?.jsonPrimitive?.intOrNull ?: 0) > 0
        return when {
            processing -> "Üretiliyor… (~$wait sn)"
            pos > 0 -> "Ücretsiz sırada: $pos. sıra (~$wait sn)"
            else -> "Bekleniyor… (~$wait sn)"
        }
    }

    private fun errorMessage(body: String): String =
        runCatching { json.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull }
            .getOrNull() ?: body.take(200)

    private fun buildPrompt(messages: List<Pair<String, String>>, charName: String, userName: String): String {
        val system = messages.filter { it.first == "system" }.joinToString("\n") { it.second }
        val turns = messages.filter { it.first != "system" }
        // Bağlam sınırını aşmamak için yeni mesajlardan geriye doğru karakter bütçesi kadar al.
        val budget = MAX_PROMPT_CHARS - system.length
        var used = 0
        val kept = ArrayDeque<String>()
        for ((role, content) in turns.asReversed()) {
            val line = "${if (role == "user") userName else charName}: $content"
            used += line.length + 1
            if (used > budget && kept.isNotEmpty()) break
            kept.addFirst(line)
        }
        return buildString {
            appendLine("[Talimat]")
            appendLine(system)
            appendLine("Aşağıdaki Türkçe sohbeti $charName olarak sürdür. Yalnızca $charName'in bir sonraki mesajını yaz.")
            appendLine()
            appendLine("[Sohbet]")
            kept.forEach { appendLine(it) }
            append("$charName:")
        }
    }

    private fun cleanReply(text: String, charName: String, userName: String): String {
        var t = text
        listOf("\n$userName:", "\n$charName:").forEach { stop ->
            val i = t.indexOf(stop)
            if (i >= 0) t = t.substring(0, i)
        }
        return t.trim()
    }

    private companion object {
        const val CLIENT_AGENT = "Kurgu:0.5:anonymous"
        const val POLL_MS = 2_000L
        const val MAX_CONTEXT_TOKENS = 4096
        const val MAX_REPLY_TOKENS = 300
        // ~4096 token bağlam - yanıt payı; Türkçe için kabaca 3 karakter/token.
        const val MAX_PROMPT_CHARS = 10_000
    }
}
