package com.faithbridge.v2.net

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.faithbridge.v2.BuildConfig
import com.faithbridge.v2.core.config.BackendUrl
import com.faithbridge.v2.core.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

enum class RegistrationError { INVALID_SERVER_URL, RELAY_DISABLED, RATE_LIMITED, NETWORK, SERVER }

class DeviceRegistrationException(val error: RegistrationError, message: String) : Exception(message)

/**
 * Token del dispositivo para el modo proxy (sin cuenta). Se pide una vez al servidor
 * (POST /v2/devices), se guarda en un archivo propio que no entra en las copias de
 * seguridad y se renueva al caducar o cuando el servidor responde 401.
 */
@Singleton
class DeviceTokenProvider @Inject constructor(
    @ApplicationContext context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = CoroutineScope(SupervisorJob() + io),
        produceFile = { context.preferencesDataStoreFile("device") },
    )
    private val mutex = Mutex()

    @Serializable
    private data class RegisterResponse(val token: String, val deviceId: String, val expiresAt: String)

    /** Devuelve un token válido para [backendUrl]; lo pide al servidor si falta, caducó o [forceRefresh]. */
    suspend fun token(backendUrl: String, forceRefresh: Boolean = false): String = mutex.withLock {
        val base = BackendUrl.httpBase(backendUrl)
            ?: throw DeviceRegistrationException(RegistrationError.INVALID_SERVER_URL, "invalid backend url")
        val prefs = store.data.first()
        val saved = prefs[TOKEN]
        val savedBase = prefs[BASE]
        val expires = prefs[EXPIRES] ?: 0L
        val stillValid = expires - System.currentTimeMillis() > RENEW_BEFORE_MS
        if (!forceRefresh && saved != null && savedBase == base && stillValid) return@withLock saved
        register(base)
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    private suspend fun register(base: String): String = withContext(io) {
        val body = """{"platform":"android","appVersion":"${BuildConfig.VERSION_NAME}"}"""
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("$base/v2/devices").post(body).build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw DeviceRegistrationException(RegistrationError.NETWORK, e.javaClass.simpleName)
        }
        response.use { res ->
            when (res.code) {
                201, 200 -> Unit
                404 -> throw DeviceRegistrationException(RegistrationError.RELAY_DISABLED, "relay disabled on server")
                429 -> throw DeviceRegistrationException(RegistrationError.RATE_LIMITED, "too many registrations")
                else -> throw DeviceRegistrationException(RegistrationError.SERVER, "http ${res.code}")
            }
            val parsed = try {
                json.decodeFromString(RegisterResponse.serializer(), res.body?.string().orEmpty())
            } catch (e: Exception) {
                throw DeviceRegistrationException(RegistrationError.SERVER, "bad response")
            }
            val expiresAt = runCatching { Instant.parse(parsed.expiresAt).toEpochMilli() }
                .getOrDefault(System.currentTimeMillis() + DEFAULT_LIFETIME_MS)
            store.edit {
                it[TOKEN] = parsed.token
                it[BASE] = base
                it[EXPIRES] = expiresAt
                it[DEVICE_ID] = parsed.deviceId
            }
            parsed.token
        }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("token")
        val BASE = stringPreferencesKey("base")
        val EXPIRES = longPreferencesKey("expires_at")
        val DEVICE_ID = stringPreferencesKey("device_id")
        const val RENEW_BEFORE_MS = 24L * 3600 * 1000
        const val DEFAULT_LIFETIME_MS = 30L * 24 * 3600 * 1000
    }
}
