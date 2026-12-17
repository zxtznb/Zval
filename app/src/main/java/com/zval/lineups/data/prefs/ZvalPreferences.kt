package com.zval.lineups.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.zvalDataStore: DataStore<Preferences> by preferencesDataStore(name = "zval_prefs")

data class ZvalPrefsSnapshot(
    val selectedMapUuid: String? = null,
    val selectedAgentUuid: String? = null,
    val keepScreenOn: Boolean = true,
    val showMinimapCallouts: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val snapshotRevision: String = "",
)

class ZvalPreferences(private val context: Context) {
    private object Keys {
        val SELECTED_MAP_UUID = stringPreferencesKey("selected_map_uuid")
        val SELECTED_AGENT_UUID = stringPreferencesKey("selected_agent_uuid")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_MINIMAP_CALLOUTS = booleanPreferencesKey("show_minimap_callouts")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val SNAPSHOT_REVISION = stringPreferencesKey("snapshot_revision")
    }

    val prefsFlow: Flow<ZvalPrefsSnapshot> = context.zvalDataStore.data.map { p ->
        ZvalPrefsSnapshot(
            selectedMapUuid = p[Keys.SELECTED_MAP_UUID],
            selectedAgentUuid = p[Keys.SELECTED_AGENT_UUID],
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            showMinimapCallouts = p[Keys.SHOW_MINIMAP_CALLOUTS] ?: false,
            lastSyncTimestamp = p[Keys.LAST_SYNC_TIMESTAMP] ?: 0L,
            snapshotRevision = p[Keys.SNAPSHOT_REVISION] ?: "",
        )
    }

    suspend fun current(): ZvalPrefsSnapshot = prefsFlow.first()

    suspend fun setSelectedMap(uuid: String?) {
        context.zvalDataStore.edit { p ->
            if (uuid == null) p.remove(Keys.SELECTED_MAP_UUID) else p[Keys.SELECTED_MAP_UUID] = uuid
        }
    }

    suspend fun setSelectedAgent(uuid: String?) {
        context.zvalDataStore.edit { p ->
            if (uuid == null) p.remove(Keys.SELECTED_AGENT_UUID) else p[Keys.SELECTED_AGENT_UUID] = uuid
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.zvalDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setShowMinimapCallouts(enabled: Boolean) {
        context.zvalDataStore.edit { it[Keys.SHOW_MINIMAP_CALLOUTS] = enabled }
    }

    suspend fun updateSnapshotMeta(revision: String, syncedAtMs: Long) {
        context.zvalDataStore.edit { p ->
            p[Keys.SNAPSHOT_REVISION] = revision
            p[Keys.LAST_SYNC_TIMESTAMP] = syncedAtMs
        }
    }
}
