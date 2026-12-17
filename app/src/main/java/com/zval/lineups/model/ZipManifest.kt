package com.zval.lineups.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val ZvalJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    prettyPrint = true
}

const val CURRENT_SCHEMA_VERSION = 2

@Serializable
data class ZipManifest(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val snapshotRevision: String = "",
    val exportedAt: Long = 0L,
    val appVersion: String = "1.0.0",
    val scope: String = "ALL",
    val lineups: List<ZipLineupDto> = emptyList(),
)

@Serializable
data class ZipLineupDto(
    val uuid: String = "",
    val title: String = "",
    val mapUuid: String = "",
    val agentUuid: String = "",
    val abilityId: String = "",
    val side: Side = Side.ANY,
    val areaTag: String? = null,
    val actionTags: List<String> = emptyList(),
    val note: String = "",
    val sourceUrl: String? = null,
    /** Raw string kept so legacy "GIF" entries can be skipped gracefully instead of failing deserialization. */
    val mediaType: String = MediaType.VIDEO.name,
    val mediaFiles: List<MediaFileEntry> = emptyList(),
    val durationMs: Long? = null,
    val aimTimestampMs: Long? = null,
    val aimFocusX: Float = 0.5f,
    val aimFocusY: Float = 0.5f,
    val targetType: TargetType = TargetType.POINT,
    val standX: Float? = null,
    val standY: Float? = null,
    val landX: Float? = null,
    val landY: Float? = null,
    val wallEndX: Float? = null,
    val wallEndY: Float? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class SnapshotMetaDto(
    val snapshotRevision: String = "",
    val generatedAt: Long = 0L,
    val agentCount: Int = 0,
    val mapCount: Int = 0,
)

@Serializable
data class SnapshotAbilityDto(
    val id: String = "",
    val slot: String = "",
    val sortOrder: Int = 9,
    val keyHint: String? = null,
    val displayName: String = "",
    val iconRelPath: String? = null,
)

@Serializable
data class SnapshotAgentDto(
    val uuid: String = "",
    val displayName: String = "",
    val englishName: String? = null,
    val iconRelPath: String = "",
    val abilities: List<SnapshotAbilityDto> = emptyList(),
)

@Serializable
data class SnapshotMapDto(
    val uuid: String = "",
    val displayName: String = "",
    val englishName: String? = null,
    val minimapRelPath: String = "",
    val callouts: List<MapCallout> = emptyList(),
)

@Serializable
data class PresetsDto(
    val areas: List<String> = emptyList(),
    val actions: List<String> = emptyList(),
)
