package com.zval.lineups.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey val uuid: String,
    val displayName: String,
    val englishName: String? = null,
    val iconLocalPath: String = "",
    val updatedAt: Long = 0L,
)

@Entity(
    tableName = "abilities",
    indices = [Index(value = ["agentUuid"])],
)
data class AbilityEntity(
    @PrimaryKey val id: String,
    val agentUuid: String,
    val slot: String,
    val sortOrder: Int = 9,
    val keyHint: String? = null,
    val displayName: String,
    val iconLocalPath: String? = null,
)

@Entity(tableName = "maps")
data class MapEntity(
    @PrimaryKey val uuid: String,
    val displayName: String,
    val englishName: String? = null,
    val minimapLocalPath: String = "",
    val calloutsJson: String = "[]",
    val updatedAt: Long = 0L,
)

/**
 * Logical foreign keys only (plain indexes, strictly NO SQLite CASCADE foreign keys)
 * so game snapshot @Upsert refreshes or importing lineups for newer agents never wipe/crash user data.
 */
@Entity(
    tableName = "lineups",
    indices = [
        Index(value = ["mapUuid"]),
        Index(value = ["agentUuid"]),
        Index(value = ["abilityId"]),
        Index(value = ["side"]),
    ],
)
data class LineupEntity(
    @PrimaryKey val uuid: String,
    val title: String = "",
    val mapUuid: String,
    val agentUuid: String,
    val abilityId: String,
    val side: String = "ANY",
    val areaTag: String? = null,
    val actionTagsJson: String = "[]",
    val note: String = "",
    val sourceUrl: String? = null,
    val mediaType: String = "VIDEO",
    val mediaFilesJson: String = "[]",
    val durationMs: Long? = null,
    val aimTimestampMs: Long? = null,
    val aimFocusX: Float = 0.5f,
    val aimFocusY: Float = 0.5f,
    val targetType: String = "POINT",
    val standX: Float? = null,
    val standY: Float? = null,
    val landX: Float? = null,
    val landY: Float? = null,
    val wallEndX: Float? = null,
    val wallEndY: Float? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Entity(
    tableName = "custom_tags",
    indices = [Index(value = ["category", "label"], unique = true)],
)
data class CustomTagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val label: String,
)
