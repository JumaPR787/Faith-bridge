package com.faithbridge.v2.stt.offline

import android.content.Context
import android.util.Log
import com.faithbridge.v2.core.di.IoDispatcher
import com.faithbridge.v2.stt.SpeechLanguages
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.Model
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Modelo pequeño de Vosk para un idioma (pensado para teléfonos: 30–80 MB). */
data class VoskModelInfo(val language: String, val name: String, val approxSizeMb: Int) {
    val url: String get() = "https://alphacephei.com/vosk/models/$name.zip"
}

sealed interface VoskModelState {
    data object NotDownloaded : VoskModelState
    data class Downloading(val progress: Float) : VoskModelState
    data object Ready : VoskModelState
    data class Failed(val reason: String) : VoskModelState
}

/**
 * Descarga, guarda y carga los modelos de Vosk para el reconocimiento sin internet.
 * Se guardan en almacenamiento interno de la app (no entran en copias de seguridad).
 * No hay modelo de criollo haitiano: sin internet ese idioma solo tiene traducción.
 */
@Singleton
class VoskModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    val catalog: List<VoskModelInfo> = listOf(
        VoskModelInfo("es", "vosk-model-small-es-0.42", 39),
        VoskModelInfo("en", "vosk-model-small-en-us-0.15", 40),
        VoskModelInfo("pt", "vosk-model-small-pt-0.3", 31),
        VoskModelInfo("fr", "vosk-model-small-fr-0.22", 41),
        VoskModelInfo("ko", "vosk-model-small-ko-0.22", 82),
        VoskModelInfo("zh", "vosk-model-small-cn-0.22", 42),
    )

    private val root = File(context.filesDir, "vosk")
    private val _states = MutableStateFlow(catalog.associate { it.language to initialState(it) })
    val states: StateFlow<Map<String, VoskModelState>> = _states.asStateFlow()

    private val loadMutex = Mutex()
    private var loaded: Pair<String, Model>? = null

    fun infoFor(language: String): VoskModelInfo? = catalog.firstOrNull { it.language == SpeechLanguages.primary(language) }

    fun isReady(language: String): Boolean = infoFor(language)?.let { readyMarker(it).exists() } == true

    private fun dirFor(info: VoskModelInfo) = File(root, info.name)
    private fun readyMarker(info: VoskModelInfo) = File(dirFor(info), ".ready")
    private fun initialState(info: VoskModelInfo): VoskModelState =
        if (readyMarker(info).exists()) VoskModelState.Ready else VoskModelState.NotDownloaded

    private fun setState(language: String, state: VoskModelState) = _states.update { it + (language to state) }

    /** Descarga y descomprime el modelo. Se puede cancelar cancelando la corrutina. */
    suspend fun download(language: String) = withContext(io) {
        val info = infoFor(language) ?: return@withContext
        if (readyMarker(info).exists()) return@withContext
        setState(info.language, VoskModelState.Downloading(0f))
        val zip = File(context.cacheDir, "${info.name}.zip")
        val staging = File(root, "${info.name}.partial")
        try {
            client.newCall(Request.Builder().url(info.url).build()).execute().use { res ->
                if (!res.isSuccessful) throw IOException("http ${res.code}")
                val body = res.body ?: throw IOException("empty body")
                val total = body.contentLength().takeIf { it > 0 } ?: (info.approxSizeMb * 1_000_000L)
                body.byteStream().use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var lastReported = 0f
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val progress = (read.toFloat() / total).coerceAtMost(0.99f) * 0.9f
                            if (progress - lastReported >= 0.01f) {
                                lastReported = progress
                                setState(info.language, VoskModelState.Downloading(progress))
                            }
                        }
                    }
                }
            }
            staging.deleteRecursively()
            unzip(zip, staging)
            // El zip trae una carpeta con el nombre del modelo; se mueve a su lugar final.
            val inner = staging.listFiles()?.singleOrNull { it.isDirectory } ?: staging
            val target = dirFor(info)
            target.deleteRecursively()
            if (!inner.renameTo(target)) throw IOException("cannot move model")
            File(target, ".ready").writeText(info.name)
            setState(info.language, VoskModelState.Ready)
        } catch (e: Exception) {
            Log.w(TAG, "Vosk model ${info.name} download failed: ${e.javaClass.simpleName}")
            setState(info.language, if (e is kotlinx.coroutines.CancellationException) VoskModelState.NotDownloaded else VoskModelState.Failed(e.javaClass.simpleName))
            if (e is kotlinx.coroutines.CancellationException) throw e
        } finally {
            zip.delete()
            staging.deleteRecursively()
        }
    }

    fun delete(language: String) {
        val info = infoFor(language) ?: return
        synchronized(this) {
            if (loaded?.first == info.language) {
                loaded?.second?.close()
                loaded = null
            }
        }
        dirFor(info).deleteRecursively()
        setState(info.language, VoskModelState.NotDownloaded)
    }

    /** Carga el modelo en memoria (≈ 100–300 MB de RAM). Se mantiene uno solo a la vez. */
    suspend fun load(language: String): Model = loadMutex.withLock {
        val info = infoFor(language) ?: throw IOException("no Vosk model for $language")
        if (!readyMarker(info).exists()) throw IOException("Vosk model not downloaded")
        loaded?.let { (lang, model) -> if (lang == info.language) return@withLock model }
        withContext(io) {
            loaded?.second?.close()
            val model = Model(dirFor(info).absolutePath)
            loaded = info.language to model
            model
        }
    }

    private fun unzip(zip: File, into: File) {
        val base = into.canonicalFile
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(base, entry.name).canonicalFile
                // Protección contra rutas que salen de la carpeta («zip slip»).
                if (!out.path.startsWith(base.path + File.separator)) throw IOException("bad zip entry")
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zis.copyTo(it) }
                }
            }
        }
    }

    private companion object {
        const val TAG = "VoskModels"
    }
}
