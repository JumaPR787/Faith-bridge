package com.faithbridge.v2.translate.offline

import com.faithbridge.v2.domain.model.TranslationProviderId
import com.faithbridge.v2.stt.SpeechLanguages
import com.faithbridge.v2.translate.TranslationErrorKind
import com.faithbridge.v2.translate.TranslationException
import com.faithbridge.v2.translate.TranslationRequest
import com.faithbridge.v2.translate.OfflineTranslator
import com.faithbridge.v2.translate.TranslatorConfig
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import com.google.mlkit.nl.translate.Translator as MlTranslator

enum class MlKitModelState { NOT_DOWNLOADED, DOWNLOADING, READY, FAILED }

/** Modelos de traducción de ML Kit (≈ 30 MB por idioma), para traducir sin internet. */
@Singleton
class MlKitModelManager @Inject constructor() {
    private val manager = RemoteModelManager.getInstance()

    /** Idiomas de la app que ML Kit sabe traducir (incluye criollo haitiano). */
    val languages: List<String> = listOf("es", "en", "pt", "fr", "ht", "ko", "zh").filter { mlKitCode(it) != null }

    private val _states = MutableStateFlow(languages.associateWith { MlKitModelState.NOT_DOWNLOADED })
    val states: StateFlow<Map<String, MlKitModelState>> = _states.asStateFlow()

    fun mlKitCode(language: String): String? = TranslateLanguage.fromLanguageTag(SpeechLanguages.primary(language))

    fun isReady(language: String): Boolean = _states.value[SpeechLanguages.primary(language)] == MlKitModelState.READY

    suspend fun refresh() {
        val downloaded = runCatching { manager.getDownloadedModels(TranslateRemoteModel::class.java).await() }
            .getOrDefault(emptySet()).map { it.language }.toSet()
        _states.update { current ->
            languages.associateWith { lang ->
                val code = mlKitCode(lang)
                when {
                    code != null && code in downloaded -> MlKitModelState.READY
                    current[lang] == MlKitModelState.DOWNLOADING -> MlKitModelState.DOWNLOADING
                    else -> MlKitModelState.NOT_DOWNLOADED
                }
            }
        }
    }

    suspend fun download(language: String) {
        val code = mlKitCode(language) ?: return
        val lang = SpeechLanguages.primary(language)
        _states.update { it + (lang to MlKitModelState.DOWNLOADING) }
        try {
            manager.download(TranslateRemoteModel.Builder(code).build(), DownloadConditions.Builder().build()).await()
            _states.update { it + (lang to MlKitModelState.READY) }
        } catch (e: Exception) {
            _states.update { it + (lang to MlKitModelState.FAILED) }
        }
    }

    suspend fun delete(language: String) {
        val code = mlKitCode(language) ?: return
        runCatching { manager.deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await() }
        refresh()
    }
}

/**
 * Traducción en el dispositivo con ML Kit. Calidad menor que un LLM y sin glosario ni
 * contexto, pero funciona sin internet y tarda unas decenas de milisegundos.
 */
@Singleton
class MlKitTranslator @Inject constructor(
    private val models: MlKitModelManager,
) : OfflineTranslator {
    override val id = TranslationProviderId.MLKIT
    private val clients = HashMap<Pair<String, String>, MlTranslator>()

    override fun supports(source: String?, target: String) =
        source != null && models.mlKitCode(source) != null && models.mlKitCode(target) != null

    override fun isUsable(config: TranslatorConfig) = true

    override suspend fun refreshModels() = models.refresh()

    override fun isReadyFor(source: String?, target: String) =
        supports(source, target) && models.isReady(source!!) && models.isReady(target)

    override fun translate(request: TranslationRequest, config: TranslatorConfig): Flow<String> = flow {
        val source = request.source ?: throw TranslationException(TranslationErrorKind.UNSUPPORTED, "unknown source")
        if (!isReadyFor(source, request.target)) throw TranslationException(TranslationErrorKind.UNSUPPORTED, "models not downloaded")
        val translator = client(models.mlKitCode(source)!!, models.mlKitCode(request.target)!!)
        val out = try {
            translator.translate(request.text).await()
        } catch (e: Exception) {
            throw TranslationException(TranslationErrorKind.UNSUPPORTED, "ml kit failed", e)
        }
        emit(out)
    }

    @Synchronized
    private fun client(source: String, target: String): MlTranslator = clients.getOrPut(source to target) {
        Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build())
    }

    @Synchronized
    fun closeAll() {
        clients.values.forEach { it.close() }
        clients.clear()
    }
}
