package com.zval.lineups.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentDao {
    @Query("SELECT * FROM agents ORDER BY displayName ASC")
    fun observeAll(): Flow<List<AgentEntity>>

    @Query("SELECT * FROM agents ORDER BY displayName ASC")
    suspend fun getAll(): List<AgentEntity>

    @Query("SELECT * FROM agents WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): AgentEntity?

    @Query("SELECT COUNT(*) FROM agents")
    suspend fun count(): Int

    @Upsert
    suspend fun upsertAll(agents: List<AgentEntity>)
}

@Dao
interface AbilityDao {
    @Query("SELECT * FROM abilities WHERE agentUuid = :agentUuid ORDER BY sortOrder ASC, slot ASC")
    fun observeByAgent(agentUuid: String): Flow<List<AbilityEntity>>

    @Query("SELECT * FROM abilities WHERE agentUuid = :agentUuid ORDER BY sortOrder ASC, slot ASC")
    suspend fun getByAgent(agentUuid: String): List<AbilityEntity>

    @Query("SELECT * FROM abilities WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AbilityEntity?

    @Upsert
    suspend fun upsertAll(abilities: List<AbilityEntity>)
}

@Dao
interface MapDao {
    @Query("SELECT * FROM maps ORDER BY displayName ASC")
    fun observeAll(): Flow<List<MapEntity>>

    @Query("SELECT * FROM maps ORDER BY displayName ASC")
    suspend fun getAll(): List<MapEntity>

    @Query("SELECT * FROM maps WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): MapEntity?

    @Query("SELECT COUNT(*) FROM maps")
    suspend fun count(): Int

    @Upsert
    suspend fun upsertAll(maps: List<MapEntity>)
}

@Dao
interface LineupDao {
    @Query("SELECT * FROM lineups ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<LineupEntity>>

    @Query("SELECT * FROM lineups ORDER BY updatedAt DESC")
    suspend fun getAll(): List<LineupEntity>

    /**
     * When filtering ATTACK or DEFENSE, always include side = 'ANY' generic lineups as well.
     */
    @Query(
        """
        SELECT * FROM lineups
        WHERE (:mapUuid IS NULL OR mapUuid = :mapUuid)
          AND (:agentUuid IS NULL OR agentUuid = :agentUuid)
          AND (:side IS NULL OR side = :side OR side = 'ANY')
          AND (:abilityId IS NULL OR abilityId = :abilityId)
          AND (:areaTag IS NULL OR areaTag = :areaTag)
        ORDER BY updatedAt DESC
        """,
    )
    fun observeFiltered(
        mapUuid: String?,
        agentUuid: String?,
        side: String?,
        abilityId: String?,
        areaTag: String?,
    ): Flow<List<LineupEntity>>

    @Query("SELECT * FROM lineups WHERE uuid = :uuid LIMIT 1")
    fun observeByUuid(uuid: String): Flow<LineupEntity?>

    @Query("SELECT * FROM lineups WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): LineupEntity?

    @Query("SELECT * FROM lineups WHERE mapUuid = :mapUuid ORDER BY updatedAt DESC")
    suspend fun getByMap(mapUuid: String): List<LineupEntity>

    @Query("SELECT * FROM lineups WHERE agentUuid = :agentUuid ORDER BY updatedAt DESC")
    suspend fun getByAgent(agentUuid: String): List<LineupEntity>

    @Query("SELECT uuid FROM lineups")
    suspend fun getAllUuids(): List<String>

    @Query("SELECT COUNT(*) FROM lineups")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(lineup: LineupEntity)

    @Upsert
    suspend fun upsertAll(lineups: List<LineupEntity>)

    @Query("DELETE FROM lineups WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface CustomTagDao {
    @Query("SELECT * FROM custom_tags WHERE category = :category ORDER BY label ASC")
    fun observeByCategory(category: String): Flow<List<CustomTagEntity>>

    @Query("SELECT * FROM custom_tags WHERE category = :category ORDER BY label ASC")
    suspend fun getByCategory(category: String): List<CustomTagEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tag: CustomTagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(tags: List<CustomTagEntity>)
}
