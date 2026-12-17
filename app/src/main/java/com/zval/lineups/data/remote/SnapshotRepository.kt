package com.zval.lineups.data.remote

import android.content.Context
import androidx.room.withTransaction
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.db.ZvalDatabase
import com.zval.lineups.data.prefs.ZvalPreferences
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.PresetsDto
import com.zval.lineups.model.SnapshotAgentDto
import com.zval.lineups.model.SnapshotMapDto
import com.zval.lineups.model.SnapshotMetaDto
import com.zval.lineups.model.ZvalJson
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

class SnapshotRepository(
    private val context: Context,
    private val database: ZvalDatabase,
    private val prefs: ZvalPreferences,
    private val apiService: ValorantApiService,
    private val diagLogger: DiagLogger,
) {
    private val assetPrefix = "file:///android_asset/valorant_snapshot"

    /**
     * Cold-start offline bootstrapper: loads bundled JSON metadata into Room via @Upsert
     * and points Coil directly at assets/ with zero first-launch file copying.
     */
    suspend fun bootstrapIfNeeded() = withContext(Dispatchers.IO) {
        try {
            val metaJson = readAssetText("valorant_snapshot/meta.json")
            val meta = ZvalJson.decodeFromString<SnapshotMetaDto>(metaJson)
            val currentPrefs = prefs.current()
            val dbHasData = database.agentDao().count() > 0 && database.mapDao().count() > 0

            if (dbHasData && currentPrefs.snapshotRevision >= meta.snapshotRevision) {
                return@withContext
            }

            val agentsDto = ZvalJson.decodeFromString(
                ListSerializer(SnapshotAgentDto.serializer()),
                readAssetText("valorant_snapshot/agents.json"),
            )
            val mapsDto = ZvalJson.decodeFromString(
                ListSerializer(SnapshotMapDto.serializer()),
                readAssetText("valorant_snapshot/maps.json"),
            )

            val agents = mutableListOf<AgentEntity>()
            val abilities = mutableListOf<AbilityEntity>()
            for (a in agentsDto) {
                agents += AgentEntity(
                    uuid = a.uuid,
                    displayName = a.displayName,
                    englishName = a.englishName,
                    iconLocalPath = if (a.iconRelPath.isNotBlank()) "$assetPrefix/${a.iconRelPath}" else "",
                    updatedAt = meta.generatedAt,
                )
                for (ab in a.abilities) {
                    abilities += AbilityEntity(
                        id = ab.id,
                        agentUuid = a.uuid,
                        slot = ab.slot,
                        sortOrder = ab.sortOrder,
                        keyHint = ab.keyHint,
                        displayName = ab.displayName,
                        iconLocalPath = ab.iconRelPath?.takeIf { it.isNotBlank() }?.let { "$assetPrefix/$it" },
                    )
                }
            }

            val maps = mapsDto.map { m ->
                MapEntity(
                    uuid = m.uuid,
                    displayName = m.displayName,
                    englishName = m.englishName,
                    minimapLocalPath = if (m.minimapRelPath.isNotBlank()) "$assetPrefix/${m.minimapRelPath}" else "",
                    calloutsJson = ZvalJson.encodeToString(ListSerializer(MapCallout.serializer()), m.callouts),
                    updatedAt = meta.generatedAt,
                )
            }

            database.withTransaction {
                database.agentDao().upsertAll(agents)
                database.abilityDao().upsertAll(abilities)
                database.mapDao().upsertAll(maps)
            }
            prefs.updateSnapshotMeta(meta.snapshotRevision, meta.generatedAt)
            diagLogger.log("BOOTSTRAP", "Loaded bundled snapshot rev=${meta.snapshotRevision} agents=${agents.size} maps=${maps.size}")
        } catch (t: Throwable) {
            diagLogger.log("BOOTSTRAP", "Failed to bootstrap bundled snapshot", t)
        }
    }

    suspend fun loadPresets(): PresetsDto = withContext(Dispatchers.IO) {
        runCatching {
            ZvalJson.decodeFromString<PresetsDto>(readAssetText("valorant_snapshot/presets.json"))
        }.getOrDefault(
            PresetsDto(
                areas = listOf("A点", "B点", "C点", "中路", "回防", "残局"),
                actions = listOf("站投", "跳投", "跑投", "蹲投", "左键", "右键", "1格蓄力", "2格蓄力", "满蓄力", "反弹"),
            ),
        )
    }

    /**
     * Manual network refresh: downloads into versioned game_assets_<ts>/, atomically @Upsert into Room,
     * then cleans up older game_assets_* directories. Never deletes or cascades user lineups.
     */
    suspend fun refreshFromNetwork(): Result<SnapshotMetaDto> = withContext(Dispatchers.IO) {
        val fetched = apiService.fetchFreshSnapshotToVersionedDir()
        fetched.fold(
            onFailure = { Result.failure(it) },
            onSuccess = { (parsed, newVersionDir) ->
                try {
                    database.withTransaction {
                        database.agentDao().upsertAll(parsed.agents)
                        database.abilityDao().upsertAll(parsed.abilities)
                        database.mapDao().upsertAll(parsed.maps)
                    }
                    val nowMs = System.currentTimeMillis()
                    prefs.updateSnapshotMeta(parsed.revision, nowMs)
                    cleanupOldGameAssetDirs(keepDirName = newVersionDir.name)
                    Result.success(
                        SnapshotMetaDto(
                            snapshotRevision = parsed.revision,
                            generatedAt = nowMs,
                            agentCount = parsed.agents.size,
                            mapCount = parsed.maps.size,
                        ),
                    )
                } catch (t: Throwable) {
                    newVersionDir.deleteRecursively()
                    diagLogger.log("SYNC", "DB transaction failed after network fetch", t)
                    Result.failure(t)
                }
            },
        )
    }

    private fun cleanupOldGameAssetDirs(keepDirName: String) {
        context.filesDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("game_assets_") && it.name != keepDirName }
            ?.forEach { it.deleteRecursively() }
    }

    private fun readAssetText(assetPath: String): String =
        context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
