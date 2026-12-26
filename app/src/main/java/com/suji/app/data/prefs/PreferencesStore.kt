package com.suji.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.suJiDataStore: DataStore<Preferences> by preferencesDataStore(name = "suji_prefs")

enum class ThemeMode(val value: Int, val label: String) {
    SYSTEM(0, "跟随系统"),
    LIGHT(1, "浅色"),
    DARK(2, "深色");

    companion object {
        fun fromValue(value: Int): ThemeMode = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val hideAmounts: Boolean = false,
    val lastBackupMillis: Long = 0L,
    val recordsSinceBackup: Int = 0
)

class PreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val DATA_REVISION = longPreferencesKey("data_revision")
        val BACKED_UP_REVISION = longPreferencesKey("backed_up_revision")
        // 兼容旧版 1.0.2 字段
        val LEGACY_RECORDS_SINCE_BACKUP = intPreferencesKey("records_since_backup")
    }

    val preferencesFlow: Flow<UserPreferences> = context.suJiDataStore.data.map { prefs ->
        val dataRev = prefs[Keys.DATA_REVISION]
        val backedUpRev = prefs[Keys.BACKED_UP_REVISION]
        val unbackedChanges = if (dataRev != null) {
            (dataRev - (backedUpRev ?: 0L)).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else {
            prefs[Keys.LEGACY_RECORDS_SINCE_BACKUP] ?: 0
        }

        UserPreferences(
            themeMode = ThemeMode.fromValue(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.value),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            hideAmounts = prefs[Keys.HIDE_AMOUNTS] ?: false,
            lastBackupMillis = prefs[Keys.LAST_BACKUP_MILLIS] ?: 0L,
            recordsSinceBackup = unbackedChanges
        )
    }

    suspend fun getHideAmounts(): Boolean {
        return context.suJiDataStore.data.map { it[Keys.HIDE_AMOUNTS] ?: false }.first()
    }

    suspend fun getDataRevision(): Long {
        val prefs = context.suJiDataStore.data.first()
        return prefs[Keys.DATA_REVISION] ?: (prefs[Keys.LEGACY_RECORDS_SINCE_BACKUP]?.toLong() ?: 0L)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.suJiDataStore.edit { it[Keys.THEME_MODE] = mode.value }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.suJiDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHideAmounts(hidden: Boolean) {
        context.suJiDataStore.edit { it[Keys.HIDE_AMOUNTS] = hidden }
    }

    suspend fun bumpDataRevision(delta: Long = 1L) {
        context.suJiDataStore.edit { prefs ->
            val current = prefs[Keys.DATA_REVISION]
                ?: (prefs[Keys.LEGACY_RECORDS_SINCE_BACKUP]?.toLong() ?: 0L)
            prefs[Keys.DATA_REVISION] = current + delta
        }
    }

    /**
     * 仅标记“导出开始时读取到的版本号”已备份；若导出期间并发写入了新账单，未备份计数会自动保留差值，不会错误归零。
     */
    suspend fun markBackedUpAtRevision(
        exportedRevision: Long,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        context.suJiDataStore.edit { prefs ->
            val current = prefs[Keys.DATA_REVISION]
                ?: (prefs[Keys.LEGACY_RECORDS_SINCE_BACKUP]?.toLong() ?: 0L)
            prefs[Keys.DATA_REVISION] = maxOf(current, exportedRevision)
            prefs[Keys.BACKED_UP_REVISION] = exportedRevision
            prefs[Keys.LAST_BACKUP_MILLIS] = timestampMillis
            prefs.remove(Keys.LEGACY_RECORDS_SINCE_BACKUP)
        }
    }
}
