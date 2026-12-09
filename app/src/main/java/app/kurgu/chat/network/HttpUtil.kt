package app.kurgu.chat.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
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

/**
 * Kullanıcının girdiği base URL'i normalize eder.
 * "http://host:1234", "http://host:1234/" ve "http://host:1234/v1" aynı sonucu verir.
 */
fun openAiEndpoint(baseUrl: String, path: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    val root = if (trimmed.endsWith("/v1")) trimmed else "$trimmed/v1"
    return root + path
}

fun normalizeBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')
