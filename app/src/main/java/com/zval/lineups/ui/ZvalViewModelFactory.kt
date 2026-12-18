package com.zval.lineups.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.Player
import com.zval.lineups.AppContainer
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.media.ImportedClipResult
import com.zval.lineups.data.prefs.ZvalPrefsSnapshot
import com.zval.lineups.data.transfer.ExportPackResult
import com.zval.lineups.model.PresetsDto
import com.zval.lineups.ui.detail.DetailDataSource
import com.zval.lineups.ui.detail.DetailViewModel
import com.zval.lineups.ui.detail.PlaybackControl
import com.zval.lineups.ui.editor.EditorDataSource
import com.zval.lineups.ui.editor.EditorViewModel
import com.zval.lineups.ui.lookup.LookupDataSource
import com.zval.lineups.ui.lookup.LookupViewModel
import com.zval.lineups.ui.settings.SettingsViewModel
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Manual ViewModel factory wiring all 4 screen ViewModels exclusively to the singleton [AppContainer].
 */
class ZvalViewModelFactory(
    private val appContext: Context,
    private val container: AppContainer,
) {
    fun lookup(): ViewModelProvider.Factory = single {
        LookupViewModel(ContainerLookupDataSource(container))
    }

    fun detail(uuid: String): ViewModelProvider.Factory = single {
        DetailViewModel(
            lineupUuid = uuid,
            source = ContainerDetailDataSource(container),
            playback = ContainerPlaybackControl(container),
            diagLogger = container.diagLogger,
        )
    }

    fun editor(
        existingUuid: String?,
        initialMapUuid: String?,
        initialAgentUuid: String?,
    ): ViewModelProvider.Factory = single {
        EditorViewModel(
            existingUuid = existingUuid,
            initialMapUuid = initialMapUuid,
            initialAgentUuid = initialAgentUuid,
            source = ContainerEditorDataSource(appContext, container),
        )
    }

    fun settings(): ViewModelProvider.Factory = single {
        SettingsViewModel(container)
    }

    private inline fun <reified T : ViewModel> single(crossinline create: () -> T): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <VM : ViewModel> create(modelClass: Class<VM>): VM {
                require(modelClass.isAssignableFrom(T::class.java)) { "Unexpected ViewModel class: $modelClass" }
                return create() as VM
            }
        }
}

private class ContainerLookupDataSource(
    private val c: AppContainer,
) : LookupDataSource {
    override val maps: Flow<List<MapEntity>> = c.database.mapDao().observeAll()
    override val agents: Flow<List<AgentEntity>> = c.database.agentDao().observeAll()
    override val prefs: Flow<ZvalPrefsSnapshot> = c.preferences.prefsFlow
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = c.database.abilityDao().observeByAgent(agentUuid)
    override fun lineups(mapUuid: String, agentUuid: String): Flow<List<LineupEntity>> =
        c.lineupRepository.observeFiltered(mapUuid, agentUuid, side = null, abilityId = null, areaTag = null)
    override suspend fun selectMap(uuid: String) = c.preferences.setSelectedMap(uuid)
    override suspend fun selectAgent(uuid: String) = c.preferences.setSelectedAgent(uuid)
    override suspend fun setShowCallouts(enabled: Boolean) = c.preferences.setShowMinimapCallouts(enabled)
    override fun mediaFile(uuid: String, name: String): File = c.mediaStorage.mediaFile(uuid, name)
}

private class ContainerDetailDataSource(
    private val c: AppContainer,
) : DetailDataSource {
    override fun observeLineup(uuid: String): Flow<LineupEntity?> = c.lineupRepository.observeByUuid(uuid)
    override val maps: Flow<List<MapEntity>> = c.database.mapDao().observeAll()
    override val agents: Flow<List<AgentEntity>> = c.database.agentDao().observeAll()
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = c.database.abilityDao().observeByAgent(agentUuid)
    override val keepScreenOn: Flow<Boolean> = c.preferences.prefsFlow.map { it.keepScreenOn }
    override fun mediaFile(uuid: String, name: String): File = c.mediaStorage.mediaFile(uuid, name)
    override suspend fun delete(uuid: String) = c.lineupRepository.deleteLineup(uuid)
    override suspend fun exportSingle(destUri: String, lineup: LineupEntity): ExportPackResult {
        val rev = c.preferences.current().snapshotRevision
        return c.zipPackTransfer.exportToUri(
            destUri = Uri.parse(destUri),
            lineups = listOf(lineup),
            snapshotRevision = rev,
            scope = "SINGLE_${lineup.uuid}",
        )
    }
}

private class ContainerPlaybackControl(
    private val c: AppContainer,
) : PlaybackControl {
    override val player: Player
        get() = c.playerHolder.acquire()

    override fun load(clip: File) {
        c.playerHolder.loadClip(clip, autoPlay = true)
    }

    override fun play() {
        c.playerHolder.acquire().play()
    }

    override fun pause() {
        c.playerHolder.acquire().pause()
    }

    override fun seekExactAndPause(positionMs: Long) {
        c.playerHolder.seekExactAndPause(positionMs)
    }

    override fun resumeLoop() {
        c.playerHolder.resumeLoop()
    }

    override fun setSpeed(speed: Float) {
        c.playerHolder.setPlaybackSpeed(speed)
    }

    override fun stopAndClear() {
        c.playerHolder.stopAndClear()
    }
}

private class ContainerEditorDataSource(
    private val appContext: Context,
    private val c: AppContainer,
) : EditorDataSource {
    override val maps: Flow<List<MapEntity>> = c.database.mapDao().observeAll()
    override val agents: Flow<List<AgentEntity>> = c.database.agentDao().observeAll()
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = c.database.abilityDao().observeByAgent(agentUuid)
    override fun observeCustomTags(category: String): Flow<List<CustomTagEntity>> = c.lineupRepository.observeCustomTags(category)
    override suspend fun loadPresets(): PresetsDto = c.snapshotRepository.loadPresets()
    override suspend fun getLineup(uuid: String): LineupEntity? = c.lineupRepository.getByUuid(uuid)
    override suspend fun saveLineup(entity: LineupEntity) = c.lineupRepository.saveLineup(entity)
    override suspend fun addCustomTag(category: String, label: String) = c.lineupRepository.addCustomTag(category, label)
    override fun mediaFile(uuid: String, fileName: String): File = c.mediaStorage.mediaFile(uuid, fileName)
    override fun deleteLineupMedia(uuid: String) {
        c.mediaStorage.deleteLineupMedia(uuid)
    }
    override suspend fun commitLineupMedia(targetUuid: String, sourceFiles: List<Pair<File, String>>) {
        c.mediaStorage.commitLineupMedia(targetUuid, sourceFiles)
    }
    override suspend fun importVideoClip(uriString: String, lineupUuid: String, aimTimeMs: Long?): ImportedClipResult =
        c.mediaStorage.importVideoClip(appContext, Uri.parse(uriString), lineupUuid, aimTimeMs)
    override suspend fun importStaticImage(uriString: String, lineupUuid: String, baseName: String): File =
        c.mediaStorage.importStaticImage(appContext, Uri.parse(uriString), lineupUuid, baseName)
    override suspend fun extractAimFrame(videoFile: File, timeMs: Long, outputJpg: File): Boolean =
        c.mediaStorage.extractAimFrame(videoFile, timeMs, outputJpg)
}
