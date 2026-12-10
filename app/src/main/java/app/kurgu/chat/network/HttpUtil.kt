package app.kurgu.chat.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * OkHttp çağrısını coroutine iptaline bağlar: coroutine iptal edilince HTTP isteği de kesilir.
 * Dönen Response mutlaka `use {}` ile kapatılmalıdır.
 */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            cont.resume(response) { response.close() }
        }

        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
}

/** Ayarlarda girilen sunucu adresinin hatalı olduğunu belirtir; arayüz bunu "Ayarlar'a git" ile gösterir. */
class ServerUrlException(message: String) : IllegalArgumentException(message)

/**
 * Kullanıcının yazdığı adresi düzeltir: boşlukları ve sondaki "/" işaretini atar,
 * şema yoksa "http://" ekler. Geçerli bir adres çıkmazsa null döner.
 * Örn. "192.168.1.20:7860" -> "http://192.168.1.20:7860"
 */
fun normalizeServerUrlOrNull(raw: String): String? {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return null
    val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
    val parsed = withScheme.toHttpUrlOrNull() ?: return null
    // "A1111/Forge" gibi metinler host olarak geçerli görünür; nokta, iki nokta veya localhost şartı aranır.
    val host = parsed.host
    val hasExplicitPort = withScheme.substringAfter("://").substringBefore('/').contains(':')
    val looksLikeHost = host == "localhost" || host.contains('.') || host.contains(':') || hasExplicitPort
    return if (looksLikeHost) withScheme else null
}

fun requireServerUrl(raw: String, label: String, example: String): String {
    if (raw.isBlank()) {
        throw ServerUrlException("$label adresi ayarlanmamış. Ayarlar'dan bilgisayarının adresini gir (örn. $example).")
    }
    return normalizeServerUrlOrNull(raw)
        ?: throw ServerUrlException("$label adresi geçersiz: \"${raw.trim()}\". Ayarlar'da şu biçimde gir: $example")
}

/**
 * OpenAI uyumlu uç nokta. "http://host:1234", "host:1234/" ve "http://host:1234/v1" aynı sonucu verir.
 */
fun openAiEndpoint(baseUrl: String, path: String): String {
    val trimmed = requireServerUrl(baseUrl, "LLM sunucu", "http://192.168.1.10:1234")
    val root = if (trimmed.endsWith("/v1")) trimmed else "$trimmed/v1"
    return root + path
}

fun normalizeBaseUrl(baseUrl: String): String =
    requireServerUrl(baseUrl, "Görsel sunucu", "http://192.168.1.20:7860")
