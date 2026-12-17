package com.zval.lineups.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.ZvalJson
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class ApiResponseWrapper<T>(
    val status: Int = 200,
    val data: List<T> = emptyList(),
)

@Serializable
data class RemoteAgentDto(
    val uuid: String = "",
    val displayName: String = "",
    val displayIcon: String? = null,
    val isPlayableCharacter: Boolean = false,
    val abilities: List<RemoteAbilityDto>? = null,
)

@Serializable
data class RemoteAbilityDto(
    val slot: String = "",
    val displayName: String = "",
    val displayIcon: String? = null,
)

@Serializable
data class RemoteMapDto(
    val uuid: String = "",
    val displayName: String = "",
    val tacticalDescription: String? = null,
    val displayIcon: String? = null,
    val xMultiplier: Double = 0.0,
    val yMultiplier: Double = 0.0,
    val xScalarToAdd: Double = 0.0,
    val yScalarToAdd: Double = 0.0,
    val callouts: List<RemoteCalloutDto>? = null,
)

@Serializable
data class RemoteCalloutDto(
    val regionName: String = "",
    val superRegion: String = "",
    val superRegionName: String = "",
    val location: RemoteLocationDto? = null,
)

@Serializable
data class RemoteLocationDto(
    val x: Double = 0.0,
    val y: Double = 0.0,
)

data class ParsedRemoteSnapshot(
    val agents: List<AgentEntity>,
    val abilities: List<AbilityEntity>,
    val maps: List<MapEntity>,
    val imageDownloads: List<Triple<String, String, Int>>, // (url, relPath, maxEdge)
    val revision: String,
)

/**
 * Pure parser for valorant-api.com responses (shared by runtime network refresh and JVM unit tests).
 */
object ValorantApiParser {
    private val slotOrderAndKey = mapOf(
        "Grenade" to Pair(0, "C"),
        "Ability1" to Pair(1, "Q"),
        "Ability2" to Pair(2, "E"),
        "Ultimate" to Pair(3, "X"),
        "GENERIC" to Pair(4, null),
        "Passive" to Pair(5, null),
    )

    fun projectCallout(
        location: RemoteLocationDto,
        xMultiplier: Double,
        yMultiplier: Double,
        xScalarToAdd: Double,
        yScalarToAdd: Double,
    ): Pair<Float, Float> {
        // Unreal 3D world axis swap verified against live valorant-api.com fixtures
        val normX = (location.y * xMultiplier + xScalarToAdd).toFloat()
        val normY = (location.x * yMultiplier + yScalarToAdd).toFloat()
        return Pair(normX, normY)
    }

    fun parseAgents(
        zhJson: String,
        enJson: String?,
        assetBasePath: String,
        nowMs: Long,
    ): Triple<List<AgentEntity>, List<AbilityEntity>, List<Triple<String, String, Int>>> {
        val zhList = ZvalJson.decodeFromString<ApiResponseWrapper<RemoteAgentDto>>(zhJson).data
        val enMap = if (!enJson.isNullOrBlank()) {
            runCatching {
                ZvalJson.decodeFromString<ApiResponseWrapper<RemoteAgentDto>>(enJson).data
                    .associate { it.uuid to it.displayName }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val agents = mutableListOf<AgentEntity>()
        val abilities = mutableListOf<AbilityEntity>()
        val downloads = mutableListOf<Triple<String, String, Int>>()

        for (dto in zhList) {
            if (!dto.isPlayableCharacter || dto.abilities == null || dto.uuid.isBlank()) continue
            val agentRel = "images/agents/${dto.uuid}.webp"
            val agentPath = if (!dto.displayIcon.isNullOrBlank()) {
                downloads += Triple(dto.displayIcon, agentRel, 256)
                "$assetBasePath/$agentRel"
            } else {
                ""
            }
            agents += AgentEntity(
                uuid = dto.uuid,
                displayName = dto.displayName,
                englishName = enMap[dto.uuid],
                iconLocalPath = agentPath,
                updatedAt = nowMs,
            )

            val seenSlots = mutableSetOf<String>()
            for (ab in dto.abilities) {
                if (ab.slot.isBlank() || !seenSlots.add(ab.slot)) continue
                val (order, keyHint) = slotOrderAndKey[ab.slot] ?: Pair(9, null)
                val abRel = "images/abilities/${dto.uuid}_${ab.slot}.webp"
                val abPath = if (!ab.displayIcon.isNullOrBlank()) {
                    downloads += Triple(ab.displayIcon, abRel, 256)
                    "$assetBasePath/$abRel"
                } else {
                    null
                }
                abilities += AbilityEntity(
                    id = "${dto.uuid}_${ab.slot}",
                    agentUuid = dto.uuid,
                    slot = ab.slot,
                    sortOrder = order,
                    keyHint = keyHint,
                    displayName = ab.displayName.ifBlank { ab.slot },
                    iconLocalPath = abPath,
                )
            }

            abilities += AbilityEntity(
                id = "${dto.uuid}_GENERIC",
                agentUuid = dto.uuid,
                slot = "GENERIC",
                sortOrder = 4,
                keyHint = null,
                displayName = "通用 / 非技能",
                iconLocalPath = null,
            )
        }
        return Triple(agents, abilities, downloads)
    }

    fun parseMaps(
        zhJson: String,
        enJson: String?,
        overrides: Map<String, Map<String, String>>,
        assetBasePath: String,
        nowMs: Long,
    ): Pair<List<MapEntity>, List<Triple<String, String, Int>>> {
        val zhList = ZvalJson.decodeFromString<ApiResponseWrapper<RemoteMapDto>>(zhJson).data
        val enMap = if (!enJson.isNullOrBlank()) {
            runCatching {
                ZvalJson.decodeFromString<ApiResponseWrapper<RemoteMapDto>>(enJson).data
                    .associate { it.uuid to it.displayName }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val maps = mutableListOf<MapEntity>()
        val downloads = mutableListOf<Triple<String, String, Int>>()

        for (dto in zhList) {
            if (dto.tacticalDescription.isNullOrBlank() || dto.displayIcon.isNullOrBlank() || dto.xMultiplier == 0.0) {
                continue
            }
            val mapRel = "images/maps/${dto.uuid}.webp"
            downloads += Triple(dto.displayIcon, mapRel, 1536)
            val mapOverrides = overrides[dto.uuid].orEmpty()

            val callouts = dto.callouts.orEmpty().mapNotNull { c ->
                val loc = c.location ?: return@mapNotNull null
                val (nx, ny) = projectCallout(
                    loc,
                    dto.xMultiplier,
                    dto.yMultiplier,
                    dto.xScalarToAdd,
                    dto.yScalarToAdd,
                )
                val overrideKey = "${c.superRegion}::${c.regionName}"
                MapCallout(
                    regionName = c.regionName,
                    superRegion = c.superRegion,
                    superRegionName = c.superRegionName,
                    displayLabel = mapOverrides[overrideKey] ?: c.regionName,
                    normX = nx,
                    normY = ny,
                    isSiteAnchor = c.regionName == "部署区",
                )
            }

            maps += MapEntity(
                uuid = dto.uuid,
                displayName = dto.displayName,
                englishName = enMap[dto.uuid],
                minimapLocalPath = "$assetBasePath/$mapRel",
                calloutsJson = ZvalJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(MapCallout.serializer()), callouts),
                updatedAt = nowMs,
            )
        }
        return Pair(maps, downloads)
    }
}

class ValorantApiService(
    private val context: Context,
    private val diagLogger: DiagLogger,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchFreshSnapshotToVersionedDir(
        overrides: Map<String, Map<String, String>> = emptyMap(),
    ): Result<Pair<ParsedRemoteSnapshot, File>> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val versionDir = File(context.filesDir, "game_assets_$nowMs")
        try {
            val agentsZh = httpGetString("https://valorant-api.com/v1/agents?isPlayableCharacter=true&language=zh-CN")
            val agentsEn = runCatching {
                httpGetString("https://valorant-api.com/v1/agents?isPlayableCharacter=true&language=en-US")
            }.getOrNull()
            val mapsZh = httpGetString("https://valorant-api.com/v1/maps?language=zh-CN")
            val mapsEn = runCatching {
                httpGetString("https://valorant-api.com/v1/maps?language=en-US")
            }.getOrNull()

            val baseUri = versionDir.absolutePath
            val (agents, abilities, agentImgs) = ValorantApiParser.parseAgents(agentsZh, agentsEn, baseUri, nowMs)
            val (maps, mapImgs) = ValorantApiParser.parseMaps(mapsZh, mapsEn, overrides, baseUri, nowMs)
            require(agents.isNotEmpty() && maps.isNotEmpty()) { "接口返回空英雄或空地图数据" }

            versionDir.mkdirs()
            for ((url, relPath, maxEdge) in (agentImgs + mapImgs)) {
                downloadAndCompressWebp(url, File(versionDir, relPath), maxEdge)
            }

            val revision = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
            val parsed = ParsedRemoteSnapshot(
                agents = agents,
                abilities = abilities,
                maps = maps,
                imageDownloads = agentImgs + mapImgs,
                revision = revision,
            )
            diagLogger.log("SYNC", "Fetched snapshot rev=$revision agents=${agents.size} maps=${maps.size}")
            Result.success(Pair(parsed, versionDir))
        } catch (t: Throwable) {
            versionDir.deleteRecursively()
            diagLogger.log("SYNC", "Network snapshot refresh failed", t)
            Result.failure(t)
        }
    }

    private fun httpGetString(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", "ZvalAndroid/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for $url")
            return resp.body?.string() ?: error("Empty body for $url")
        }
    }

    private fun downloadAndCompressWebp(url: String, dest: File, maxEdge: Int) {
        dest.parentFile?.mkdirs()
        val req = Request.Builder().url(url).header("User-Agent", "ZvalAndroid/1.0").build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} downloading $url")
            resp.body?.bytes() ?: error("Empty image body $url")
        }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: error("Failed to decode $url")
        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > maxEdge) {
            val ratio = maxEdge.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        FileOutputStream(dest).use { fos ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 84, fos)
            } else {
                @Suppress("DEPRECATION")
                scaled.compress(Bitmap.CompressFormat.WEBP, 84, fos)
            }
        }
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
    }
}
