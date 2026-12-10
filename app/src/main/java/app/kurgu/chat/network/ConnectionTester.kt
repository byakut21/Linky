package app.kurgu.chat.network

import app.kurgu.chat.data.CloudProviders
import app.kurgu.chat.data.ImageBackendType
import app.kurgu.chat.util.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Ayarlar ekranındaki "Bağlantıyı test et" düğmeleri için hızlı kontroller. */
object ConnectionTester {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    data class LlmResult(val message: String, val models: List<String> = emptyList())

    suspend fun testLlm(baseUrl: String, apiKey: String): LlmResult = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder().url(openAiEndpoint(baseUrl, "/models")).get()
            if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
            client.newCall(builder.build()).await().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext LlmResult("Sunucu yanıt verdi ama hata döndü: ${resp.code}")
                val models = runCatching {
                    json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
                        ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                }.getOrNull().orEmpty()
                LlmResult(
                    if (models.isEmpty()) "✓ Bağlandı (model listesi alınamadı)" else "✓ Bağlandı. ${models.size} model bulundu.",
                    models
                )
            }
        } catch (e: ServerUrlException) {
            LlmResult(e.message.orEmpty())
        } catch (e: IOException) {
            LlmResult(networkHint(e))
        }
    }

    /** Venice: anahtarı doğrular ve görsel modellerini listeler. */
    suspend fun testVenice(baseUrl: String, apiKey: String): LlmResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext LlmResult("Önce Venice API anahtarını gir.")
        try {
            val root = normalizeBaseUrl(baseUrl.ifBlank { CloudProviders.VENICE_BASE_URL })
            val req = Request.Builder().url("$root/models?type=image").header("Authorization", "Bearer $apiKey").get().build()
            client.newCall(req).await().use { resp ->
                val body = resp.body?.string().orEmpty()
                when {
                    resp.code == 401 -> LlmResult("API anahtarı geçersiz.")
                    !resp.isSuccessful -> LlmResult("Venice hata döndü: ${resp.code}")
                    else -> {
                        val models = runCatching {
                            json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
                                ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                        }.getOrNull().orEmpty()
                        LlmResult("✓ Venice bağlandı. ${models.size} görsel modeli bulundu.", models)
                    }
                }
            }
        } catch (e: ServerUrlException) {
            LlmResult(e.message.orEmpty())
        } catch (e: IOException) {
            LlmResult(networkHint(e))
        }
    }

    suspend fun testImage(type: ImageBackendType, baseUrl: String): String = withContext(Dispatchers.IO) {
        try {
            val root = normalizeBaseUrl(baseUrl)
            val path = if (type == ImageBackendType.A1111) "/sdapi/v1/sd-models" else "/system_stats"
            client.newCall(Request.Builder().url(root + path).get().build()).await().use { resp ->
                when {
                    resp.isSuccessful && type == ImageBackendType.A1111 -> {
                        val count = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray.size }.getOrDefault(0)
                        "✓ A1111/Forge bağlandı. $count model yüklü."
                    }
                    resp.isSuccessful -> "✓ ComfyUI bağlandı."
                    resp.code == 404 && type == ImageBackendType.A1111 ->
                        "Sunucuya ulaşıldı ama API kapalı. A1111/Forge'u --api parametresiyle başlat."
                    resp.code == 404 ->
                        "Sunucuya ulaşıldı ama ComfyUI yanıtı alınamadı. Adres ve portu kontrol et (varsayılan 8188)."
                    else -> "Sunucu hata döndü: ${resp.code}"
                }
            }
        } catch (e: ServerUrlException) {
            e.message.orEmpty()
        } catch (e: IOException) {
            networkHint(e)
        }
    }

    private fun networkHint(e: IOException): String = when (e) {
        is ConnectException, is SocketTimeoutException ->
            "Bağlanılamadı. İnternet bağlantını kontrol et. Yerel sunucu kullanıyorsan telefonla aynı Wi-Fi'da ve --listen ile başlatılmış olmalı."
        is UnknownHostException -> "Adres bulunamadı. Bilgisayarın yerel IP adresini kullan (örn. 192.168.1.20)."
        else -> "Bağlantı hatası: ${e.message}"
    }
}
