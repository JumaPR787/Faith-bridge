package com.faithbridge.v2.data.settings

import com.faithbridge.v2.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow

/** Fuente única de verdad para los ajustes de la app. */
interface SettingsRepository {
    /** Emite los ajustes actuales (ya corregidos) y cada cambio posterior. */
    val settings: Flow<AppSettings>

    /** Aplica un cambio de forma atómica. El resultado se corrige antes de guardarse. */
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
