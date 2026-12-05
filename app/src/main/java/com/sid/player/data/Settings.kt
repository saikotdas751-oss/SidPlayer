package com.sid.player.data

import android.content.Context
import android.provider.Settings
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.sidStore by preferencesDataStore(name = "sid_settings")

data class AppSettings(
    val reducedMotion: Boolean = false,
    val spinArtwork: Boolean = true,
    val visualizerEnabled: Boolean = true,
    val eqEnabled: Boolean = false,
    /** Index of the device preset, or -1 when the user shaped the bands by hand. */
    val eqPreset: Int = -1,
    val eqLevels: List<Int> = emptyList(),
    val bassEnabled: Boolean = false,
    val bassStrength: Int = 500,
    val loaded: Boolean = false,
)

class SettingsRepository(private val context: Context) {

    private object K {
        val reduced = booleanPreferencesKey("reduced_motion")
        val spin = booleanPreferencesKey("spin_artwork")
        val visualizer = booleanPreferencesKey("visualizer")
        val eqEnabled = booleanPreferencesKey("eq_enabled")
        val eqPreset = intPreferencesKey("eq_preset")
        val eqLevels = stringPreferencesKey("eq_levels")
        val bassEnabled = booleanPreferencesKey("bass_enabled")
        val bassStrength = intPreferencesKey("bass_strength")
    }

    /** If the person never chose, follow Android's "remove animations" accessibility setting. */
    private fun systemReducedMotion(): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (e: Exception) {
        false
    }

    val flow: Flow<AppSettings> = context.sidStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            AppSettings(
                reducedMotion = p[K.reduced] ?: systemReducedMotion(),
                spinArtwork = p[K.spin] ?: true,
                visualizerEnabled = p[K.visualizer] ?: true,
                eqEnabled = p[K.eqEnabled] ?: false,
                eqPreset = p[K.eqPreset] ?: -1,
                eqLevels = p[K.eqLevels]?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList(),
                bassEnabled = p[K.bassEnabled] ?: false,
                bassStrength = p[K.bassStrength] ?: 500,
                loaded = true,
            )
        }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.sidStore.edit { block(it) }
    }

    suspend fun setReducedMotion(v: Boolean) = edit { it[K.reduced] = v }
    suspend fun setSpinArtwork(v: Boolean) = edit { it[K.spin] = v }
    suspend fun setVisualizer(v: Boolean) = edit { it[K.visualizer] = v }
    suspend fun setEqEnabled(v: Boolean) = edit { it[K.eqEnabled] = v }
    suspend fun setEqPreset(v: Int) = edit { it[K.eqPreset] = v }
    suspend fun setEqLevels(v: List<Int>) = edit { it[K.eqLevels] = v.joinToString(",") }
    suspend fun setEqManual(levels: List<Int>) = edit {
        it[K.eqPreset] = -1
        it[K.eqLevels] = levels.joinToString(",")
    }
    suspend fun setBassEnabled(v: Boolean) = edit { it[K.bassEnabled] = v }
    suspend fun setBassStrength(v: Int) = edit { it[K.bassStrength] = v }
}
