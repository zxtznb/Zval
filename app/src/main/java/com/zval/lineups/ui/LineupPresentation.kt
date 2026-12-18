package com.zval.lineups.ui

import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.transfer.ZipPackEngine
import com.zval.lineups.model.MediaFileEntry
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.Side
import com.zval.lineups.model.TargetType
import java.util.Locale

/** Pure presentation helpers shared by every screen and ViewModel (JVM-testable, no Android types). */
object LineupPresentation {
    const val UNKNOWN_AGENT_LABEL = "未知英雄 · 请前往设置页更新游戏数据"
    const val UNKNOWN_MAP_LABEL = "未知地图 · 请前往设置页更新游戏数据"
    const val UNKNOWN_MAP_AND_AGENT_LABEL = "未知地图与英雄 · 请前往设置页更新游戏数据"
    const val UNKNOWN_ABILITY_LABEL = "未知技能"

    fun unknownDataBannerLabel(unknownMap: Boolean, unknownAgent: Boolean): String = when {
        unknownMap && unknownAgent -> UNKNOWN_MAP_AND_AGENT_LABEL
        unknownMap -> UNKNOWN_MAP_LABEL
        else -> UNKNOWN_AGENT_LABEL
    }

    /** Slots surfaced in filters: 4 active abilities + the per-agent GENERIC slot (Passive hidden). */
    private val FILTER_SLOTS = setOf("Grenade", "Ability1", "Ability2", "Ultimate", "GENERIC")

    fun filterableAbilities(all: List<AbilityEntity>): List<AbilityEntity> =
        all.filter { it.slot in FILTER_SLOTS }.sortedBy { it.sortOrder }

    /** Short key chip text: C / Q / E / X, or 通 for the GENERIC slot. */
    fun abilityKeyLabel(ability: AbilityEntity?): String = when {
        ability == null -> "?"
        ability.slot == "GENERIC" -> "通"
        else -> ability.keyHint ?: ability.slot.take(1)
    }

    /** Short ability label used in chips, e.g. 毒幕(E) / 通用. */
    fun abilityShortLabel(ability: AbilityEntity?): String = when {
        ability == null -> UNKNOWN_ABILITY_LABEL
        ability.slot == "GENERIC" -> "通用"
        ability.keyHint != null -> "${ability.displayName}(${ability.keyHint})"
        else -> ability.displayName
    }

    fun abilityChipName(ability: AbilityEntity): String =
        if (ability.slot == "GENERIC") "通用" else ability.displayName

    fun sideLabel(side: String): String = when (side) {
        Side.ATTACK.name -> "进攻"
        Side.DEFENSE.name -> "防守"
        else -> "通用"
    }

    fun sideLongLabel(side: String): String = when (side) {
        Side.ATTACK.name -> "进攻方"
        Side.DEFENSE.name -> "防守方"
        else -> "攻防通用"
    }

    fun targetLabel(targetType: String): String = if (targetType == TargetType.WALL.name) "墙体" else "单点"

    fun formatSeconds(ms: Long?): String {
        if (ms == null || ms <= 0L) return "--"
        return String.format(Locale.US, "%.1fs", ms / 1000.0)
    }

    /** Zero-padded seconds readout used on the progress bar (03.6s). */
    fun formatClock(ms: Long): String = String.format(Locale.US, "%04.1fs", ms.coerceAtLeast(0L) / 1000.0)

    fun actionTags(entity: LineupEntity): List<String> = ZipPackEngine.decodeActionTags(entity.actionTagsJson)

    fun mediaFiles(entity: LineupEntity): List<MediaFileEntry> = ZipPackEngine.decodeMediaFiles(entity.mediaFilesJson)

    /**
     * Static cover: VIDEO uses AIM_FRAME (aim.jpg); IMAGES uses the AIM-tagged image or the first image.
     */
    fun coverFileName(entity: LineupEntity): String? {
        val files = mediaFiles(entity)
        return if (entity.mediaType == MediaType.IMAGES.name) {
            (files.firstOrNull { it.role == MediaRole.AIM } ?: files.firstOrNull())?.file
        } else {
            files.firstOrNull { it.role == MediaRole.AIM_FRAME }?.file
        }
    }

    fun clipFileName(entity: LineupEntity): String? =
        mediaFiles(entity).firstOrNull { it.role == MediaRole.CLIP }?.file

    fun imageFiles(entity: LineupEntity): List<MediaFileEntry> =
        mediaFiles(entity).filter { it.role == MediaRole.STAND || it.role == MediaRole.AIM || it.role == MediaRole.LAND }
            .sortedBy { roleOrder(it.role) }

    fun imageRoleLabel(role: MediaRole): String = when (role) {
        MediaRole.STAND -> "站位图"
        MediaRole.AIM -> "瞄点图"
        MediaRole.LAND -> "落点图"
        MediaRole.AIM_FRAME -> "瞄点图"
        MediaRole.CLIP -> "短片"
    }

    private fun roleOrder(role: MediaRole): Int = when (role) {
        MediaRole.STAND -> 0
        MediaRole.AIM -> 1
        MediaRole.LAND -> 2
        else -> 3
    }

    /** Minimap anchor used for clustering: landing point, falling back to stand position. */
    fun anchorOf(entity: LineupEntity): Pair<Float, Float>? {
        val lx = entity.landX
        val ly = entity.landY
        if (lx != null && ly != null) return lx to ly
        val sx = entity.standX
        val sy = entity.standY
        if (sx != null && sy != null) return sx to sy
        return null
    }

    /** Label for the source button, derived from the cleaned URL host. */
    fun sourceButtonLabel(url: String): String = when {
        url.contains("bilibili.com") || url.contains("b23.tv") -> "↗ 打开 B站原视频溯源"
        url.contains("douyin.com") -> "↗ 打开抖音原视频溯源"
        else -> "↗ 打开原视频溯源"
    }
}

/**
 * In-memory side / ability / area filter applied to the map+agent scoped query result.
 * Side semantics mirror LineupDao.observeFiltered: ATTACK or DEFENSE always include ANY.
 */
object LineupFilter {
    fun matchesSide(lineupSide: String, filter: Side?): Boolean = when (filter) {
        null, Side.ANY -> true
        else -> lineupSide == filter.name || lineupSide == Side.ANY.name
    }

    fun apply(
        lineups: List<LineupEntity>,
        side: Side?,
        abilityId: String?,
        areaTag: String?,
    ): List<LineupEntity> = lineups.filter { lu ->
        matchesSide(lu.side, side) &&
            (abilityId == null || lu.abilityId == abilityId) &&
            (areaTag == null || lu.areaTag == areaTag)
    }
}
