package com.zval.lineups.model

import kotlinx.serialization.Serializable

@Serializable
enum class Side {
    ATTACK,
    DEFENSE,
    ANY,
}

@Serializable
enum class MediaType {
    VIDEO,
    IMAGES,
}

@Serializable
enum class TargetType {
    POINT,
    WALL,
}

@Serializable
enum class MediaRole {
    CLIP,
    AIM_FRAME,
    STAND,
    AIM,
    LAND,
}

@Serializable
data class MediaFileEntry(
    val file: String = "",
    val role: MediaRole = MediaRole.CLIP,
)

@Serializable
data class MapCallout(
    val regionName: String = "",
    val superRegion: String = "",
    val superRegionName: String = "",
    val displayLabel: String = "",
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val isSiteAnchor: Boolean = false,
)

enum class ImportConflictPolicy {
    KEEP_LOCAL_SKIP,
    OVERWRITE_IF_NEWER,
    FORCE_OVERWRITE,
}

data class ImportSummary(
    val added: Int = 0,
    val updated: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val warnings: List<String> = emptyList(),
)

data class MediaWarning(
    val code: String,
    val message: String,
)

object LineupDisplayTitleFormatter {
    fun format(
        rawTitle: String,
        areaTag: String?,
        mapName: String,
        abilityName: String,
        actionTags: List<String>,
    ): String {
        val trimmed = rawTitle.trim()
        if (trimmed.isNotEmpty()) return trimmed
        val location = areaTag?.trim()?.takeIf { it.isNotEmpty() } ?: mapName
        val firstAction = actionTags.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        return listOfNotNull(location, abilityName.takeIf { it.isNotBlank() }, firstAction)
            .joinToString(" · ")
    }
}

object SourceUrlSanitizer {
    private val URL_REGEX = Regex("""https?://[A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]+""")

    /** Extract clean http(s) URL from Bilibili/Douyin share copy containing Chinese prefixes/suffixes. */
    fun extractCleanUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = URL_REGEX.find(raw.trim()) ?: return null
        return match.value.trimEnd('.', ',', ';', ')', ']', '}', '"', '\'')
    }
}
