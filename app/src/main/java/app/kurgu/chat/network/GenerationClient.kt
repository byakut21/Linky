package app.kurgu.chat.network

import app.kurgu.chat.data.CloudProviders
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.data.ProviderConfig
import app.kurgu.chat.util.MediaStorage
import app.kurgu.chat.util.json
import app.kurgu.chat.workflow.WorkflowRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class GenerationClient(
    private val workflowRepository: WorkflowRepository,
    private val hordeClient: HordeClient
) {
    // A1111 /txt2img isteği görsel bitene kadar yanıt vermez; varsayılan 10 sn okuma süresi yetmez.
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun generateImage(
        config: ProviderConfig,
        prompt: String,
        negativePrompt: String,
        mediaStorage: MediaStorage,
        onStatus: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        when (config.imageBackendType) {
            ImageBackendType.A1111 -> generateImageA1111(config, prompt, negativePrompt, mediaStorage, onStatus)
            ImageBackendType.COMFYUI -> generateImageComfy(config, prompt, negativePrompt, mediaStorage, onStatus)
            ImageBackendType.VENICE -> generateImageVenice(config, prompt, negativePrompt, mediaStorage, onStatus)
            ImageBackendType.HORDE -> {
                val bytes = hordeClient.generateImage(
                    baseUrl = config.imageBaseUrl,
                    apiKey = config.imageApiKey,
                    model = config.imageModel,
                    prompt = prompt,
                    negativePrompt = negativePrompt,
                    onStatus = onStatus
                )
                onStatus("Görsel tamamlandı")
                mediaStorage.saveImage(bytes, extension = "webp")
            }
        }
    }

    suspend fun generateVideoWithComfy(
        config: ProviderConfig,
        prompt: String,
        negativePrompt: String,
        mediaStorage: MediaStorage,
        onStatus: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (config.imageBackendType == ImageBackendType.VENICE || config.imageBackendType == ImageBackendType.HORDE) {
            throw IllegalStateException("Video üretimi şimdilik yalnızca ComfyUI ile destekleniyor. Bulut video desteği sonraki sürümde.")
        }
        normalizeBaseUrl(config.imageBaseUrl)
        onStatus("Video işi gönderiliyor")

        val workflowPatched = workflowRepository.buildVideoWorkflow(
            config = config,
            positivePrompt = prompt,
            negativePrompt = negativePrompt
        )

        val promptId = submitComfyWorkflow(config.imageBaseUrl, workflowPatched)

        onStatus("Video işleniyor")
        // Video üretimi dakikalar sürebilir: 20 dakikaya kadar bekle.
        val outputs = waitForComfyOutputs(config.imageBaseUrl, promptId, maxWaitMs = 20 * 60_000L, onStatus)
        val videoFile = outputs.firstOrNull {
            val filename = it["filename"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            filename.endsWith(".mp4") || filename.endsWith(".webm")
        } ?: throw IllegalStateException("Video çıktısı bulunamadı. VHS yoksa SaveWEBM düğümü ekleyin.")

        val filename = videoFile["filename"]?.jsonPrimitive?.content ?: throw IllegalStateException("filename yok")
        val subfolder = videoFile["subfolder"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val type = videoFile["type"]?.jsonPrimitive?.contentOrNull ?: "output"

        onStatus("Video indiriliyor")
        val bytes = downloadComfyFile(config.imageBaseUrl, filename, subfolder, type)
        onStatus("Video tamamlandı")
        mediaStorage.saveVideo(bytes, extension = filename.substringAfterLast('.', "mp4"))
    }

    private suspend fun generateImageA1111(
        config: ProviderConfig,
        prompt: String,
        negativePrompt: String,
        mediaStorage: MediaStorage,
        onStatus: suspend (String) -> Unit
    ): String {
        normalizeBaseUrl(config.imageBaseUrl)
        onStatus("Görsel isteği gönderiliyor")
        val payload = buildJsonObject {
            put("prompt", JsonPrimitive(prompt))
            put("negative_prompt", JsonPrimitive(negativePrompt))
            put("steps", JsonPrimitive(25))
            put("width", JsonPrimitive(768))
            put("height", JsonPrimitive(1024))
            put("sampler_name", JsonPrimitive("DPM++ 2M"))
            put("seed", JsonPrimitive(-1))
        }

        val req = Request.Builder()
            .url(normalizeBaseUrl(config.imageBaseUrl) + "/sdapi/v1/txt2img")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val body = client.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("A1111 isteği başarısız: ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }
        val firstImage = json.parseToJsonElement(body).jsonObject["images"]?.jsonArray
            ?.firstOrNull()?.jsonPrimitive?.content
            ?: throw IllegalStateException("A1111 görsel döndürmedi")

        onStatus("Görsel çözümleniyor")
        // "data:image/png;base64,XXXX" biçimi de desteklenir.
        val b64 = if (firstImage.startsWith("data:")) firstImage.substringAfter(',') else firstImage
        val bytes = b64.decodeBase64()?.toByteArray()
            ?: throw IllegalStateException("Base64 çözümlenemedi")
        onStatus("Görsel tamamlandı")
        return mediaStorage.saveImage(bytes)
    }

    /** Venice.ai bulut görsel üretimi (POST /image/generate). Telefon dışında sunucu gerektirmez. */
    private suspend fun generateImageVenice(
        config: ProviderConfig,
        prompt: String,
        negativePrompt: String,
        mediaStorage: MediaStorage,
        onStatus: suspend (String) -> Unit
    ): String {
        val apiKey = config.imageApiKey.ifBlank { config.llmApiKey }.trim()
        if (apiKey.isBlank()) {
            throw ServerUrlException("Venice API anahtarı girilmemiş. Ayarlar'dan Venice API anahtarını ekle.")
        }
        val base = normalizeBaseUrl(config.imageBaseUrl.ifBlank { CloudProviders.VENICE_BASE_URL })
        onStatus("Bulutta görsel üretiliyor")
        val payload = buildJsonObject {
            put("model", JsonPrimitive(config.imageModel.ifBlank { CloudProviders.VENICE_DEFAULT_IMAGE_MODEL }))
            put("prompt", JsonPrimitive(prompt.take(1500)))
            put("negative_prompt", JsonPrimitive(negativePrompt.take(1500)))
            put("width", JsonPrimitive(832))
            put("height", JsonPrimitive(1216))
            put("format", JsonPrimitive("png"))
            put("safe_mode", JsonPrimitive(false))
            put("hide_watermark", JsonPrimitive(true))
            put("seed", JsonPrimitive(kotlin.random.Random.nextInt(1, 999_999_999)))
        }
        val req = Request.Builder()
            .url("$base/image/generate")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val body = client.newCall(req).await().use { resp ->
            val text = resp.body?.string().orEmpty()
            when {
                resp.code == 401 -> throw ServerUrlException("Venice API anahtarı geçersiz. Ayarlar'dan kontrol et.")
                resp.code == 402 -> throw IllegalStateException("Venice hesabında yeterli bakiye yok.")
                resp.code == 422 -> throw IllegalStateException("İstem içerik politikasına takıldı; farklı bir tarif dene.")
                !resp.isSuccessful -> throw IllegalStateException("Venice görsel hatası: ${resp.code} ${text.take(300)}")
            }
            text
        }
        val b64 = json.parseToJsonElement(body).jsonObject["images"]?.jsonArray
            ?.firstOrNull()?.jsonPrimitive?.content
            ?: throw IllegalStateException("Venice görsel döndürmedi")
        onStatus("Görsel kaydediliyor")
        val clean = if (b64.startsWith("data:")) b64.substringAfter(',') else b64
        val bytes = clean.decodeBase64()?.toByteArray() ?: throw IllegalStateException("Görsel çözümlenemedi")
        onStatus("Görsel tamamlandı")
        return mediaStorage.saveImage(bytes, extension = "png")
    }

    private suspend fun generateImageComfy(
        config: ProviderConfig,
        prompt: String,
        negativePrompt: String,
        mediaStorage: MediaStorage,
        onStatus: suspend (String) -> Unit
    ): String {
        normalizeBaseUrl(config.imageBaseUrl)
        onStatus("ComfyUI işi gönderiliyor")

        val workflowPatched = workflowRepository.buildImageWorkflow(
            config = config,
            positivePrompt = prompt,
            negativePrompt = negativePrompt
        )

        val promptId = submitComfyWorkflow(config.imageBaseUrl, workflowPatched)

        onStatus("ComfyUI işleniyor")
        val outputs = waitForComfyOutputs(config.imageBaseUrl, promptId, maxWaitMs = 5 * 60_000L, onStatus)
        val imageFile = outputs.firstOrNull {
            val name = it["filename"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")
        } ?: throw IllegalStateException("Görsel çıktısı bulunamadı")

        val filename = imageFile["filename"]?.jsonPrimitive?.content ?: throw IllegalStateException("filename yok")
        val subfolder = imageFile["subfolder"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val type = imageFile["type"]?.jsonPrimitive?.contentOrNull ?: "output"

        onStatus("Görsel indiriliyor")
        val bytes = downloadComfyFile(config.imageBaseUrl, filename, subfolder, type)
        onStatus("Görsel tamamlandı")
        return mediaStorage.saveImage(bytes, extension = filename.substringAfterLast('.', "png"))
    }

    private suspend fun submitComfyWorkflow(baseUrl: String, workflow: JsonObject): String {
        val submitBody = buildJsonObject {
            put("prompt", workflow)
        }

        val submitReq = Request.Builder()
            .url(normalizeBaseUrl(baseUrl) + "/prompt")
            .post(submitBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val body = client.newCall(submitReq).await().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                // ComfyUI, eksik model/düğüm gibi hataları gövdede açıklar.
                throw IllegalStateException("ComfyUI prompt hatası: ${resp.code} ${text.take(400)}")
            }
            text
        }

        return json.parseToJsonElement(body)
            .jsonObject["prompt_id"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("prompt_id bulunamadı")
    }

    private suspend fun waitForComfyOutputs(
        baseUrl: String,
        promptId: String,
        maxWaitMs: Long,
        onStatus: suspend (String) -> Unit
    ): List<JsonObject> {
        val historyUrl = normalizeBaseUrl(baseUrl) + "/history/$promptId"
        val pollMs = 2_000L
        val startedAt = System.currentTimeMillis()
        while (System.currentTimeMillis() - startedAt < maxWaitMs) {
            coroutineContext.ensureActive()
            val elapsedSec = (System.currentTimeMillis() - startedAt) / 1000
            onStatus("İşleniyor… ${elapsedSec} sn")
            val req = Request.Builder().url(historyUrl).get().build()
            val body = client.newCall(req).await().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else null
            }
            if (body != null) {
                val promptObj = runCatching { json.parseToJsonElement(body).jsonObject[promptId]?.jsonObject }.getOrNull()

                val statusObj = promptObj?.get("status")?.jsonObject
                val statusStr = statusObj?.get("status_str")?.jsonPrimitive?.contentOrNull
                if (statusStr == "error") {
                    throw IllegalStateException("ComfyUI işi hata ile bitti. ComfyUI konsolunu kontrol edin.")
                }

                val outputs = promptObj?.get("outputs")?.jsonObject
                if (outputs != null && outputs.isNotEmpty()) {
                    val files = mutableListOf<JsonObject>()
                    outputs.values.forEach { node ->
                        val nObj = node.jsonObject
                        nObj["images"]?.jsonArray?.forEach { item -> files += item.jsonObject }
                        nObj["gifs"]?.jsonArray?.forEach { item -> files += item.jsonObject }
                        nObj["videos"]?.jsonArray?.forEach { item -> files += item.jsonObject }
                    }
                    if (files.isNotEmpty()) return files
                }
            }
            delay(pollMs)
        }
        throw IllegalStateException("ComfyUI çıktısı zamanında gelmedi (${maxWaitMs / 60_000} dk)")
    }

    private suspend fun downloadComfyFile(
        baseUrl: String,
        filename: String,
        subfolder: String,
        type: String
    ): ByteArray {
        val url = (normalizeBaseUrl(baseUrl) + "/view").toHttpUrl().newBuilder()
            .addQueryParameter("filename", filename)
            .addQueryParameter("subfolder", subfolder)
            .addQueryParameter("type", type)
            .build()
        val req = Request.Builder().url(url).get().build()
        return client.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Comfy dosya indirme hatası: ${resp.code}")
            }
            resp.body?.bytes() ?: throw IllegalStateException("Dosya boş döndü")
        }
    }
}
