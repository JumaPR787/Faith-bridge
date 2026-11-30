package com.faithbridge.v2.translate.providers

import com.faithbridge.v2.translate.TranslationErrorKind
import com.faithbridge.v2.translate.TranslationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Abre una petición HTTP con respuesta SSE y emite el contenido de cada línea «data:». */
fun sseData(client: OkHttpClient, request: Request): Flow<String> = callbackFlow {
    val call = client.newCall(request)
    launch(Dispatchers.IO) {
        try {
            call.execute().use { res ->
                if (!res.isSuccessful) {
                    val body = runCatching { res.peekBody(512).string() }.getOrDefault("")
                    throw TranslationException(httpKind(res.code, body), "http ${res.code}")
                }
                val source = res.body?.source() ?: throw TranslationException(TranslationErrorKind.NETWORK, "empty body")
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) send(line.substring(5).trimStart())
                }
            }
            close()
        } catch (e: TranslationException) {
            close(e)
        } catch (e: IOException) {
            close(if (call.isCanceled()) null else TranslationException(TranslationErrorKind.NETWORK, e.javaClass.simpleName, e))
        }
    }
    awaitClose { call.cancel() }
}

fun httpKind(code: Int, body: String = ""): TranslationErrorKind = when (code) {
    401, 403 -> TranslationErrorKind.AUTH
    429 -> if (body.contains("quota")) TranslationErrorKind.QUOTA else TranslationErrorKind.NETWORK
    400, 404, 422 -> TranslationErrorKind.CONFIG
    in 500..599 -> TranslationErrorKind.SERVICE_UNAVAILABLE
    else -> TranslationErrorKind.NETWORK
}
