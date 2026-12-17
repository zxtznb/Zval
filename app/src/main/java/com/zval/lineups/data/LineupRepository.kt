package com.zval.lineups.data

import com.zval.lineups.data.db.CustomTagDao
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupDao
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.media.MediaStorageManager
import com.zval.lineups.model.Side
import com.zval.lineups.model.SourceUrlSanitizer
import kotlinx.coroutines.flow.Flow

class LineupRepository(
    private val lineupDao: LineupDao,
    private val customTagDao: CustomTagDao,
    private val mediaStorage: MediaStorageManager,
) {
    fun observeAll(): Flow<List<LineupEntity>> = lineupDao.observeAll()

    fun observeFiltered(
        mapUuid: String?,
        agentUuid: String?,
        side: Side?,
        abilityId: String?,
        areaTag: String?,
    ): Flow<List<LineupEntity>> = lineupDao.observeFiltered(
        mapUuid = mapUuid,
        agentUuid = agentUuid,
        side = side?.name,
        abilityId = abilityId,
        areaTag = areaTag,
    )

    fun observeByUuid(uuid: String): Flow<LineupEntity?> = lineupDao.observeByUuid(uuid)

    suspend fun getByUuid(uuid: String): LineupEntity? = lineupDao.getByUuid(uuid)

    suspend fun saveLineup(entity: LineupEntity) {
        val sanitized = entity.copy(
            sourceUrl = SourceUrlSanitizer.extractCleanUrl(entity.sourceUrl),
            aimFocusX = entity.aimFocusX.coerceIn(0f, 1f),
            aimFocusY = entity.aimFocusY.coerceIn(0f, 1f),
        )
        lineupDao.upsert(sanitized)
    }

    suspend fun deleteLineup(uuid: String) {
        lineupDao.deleteByUuid(uuid)
        mediaStorage.deleteLineupMedia(uuid)
    }

    fun observeCustomTags(category: String): Flow<List<CustomTagEntity>> =
        customTagDao.observeByCategory(category)

    suspend fun addCustomTag(category: String, rawLabel: String) {
        val label = rawLabel.trim()
        if (label.isEmpty()) return
        customTagDao.insertIgnore(CustomTagEntity(category = category, label = label))
    }
}
