package com.zval.lineups.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zval.lineups.AppContainer
import com.zval.lineups.data.media.StorageStats
import com.zval.lineups.data.prefs.ZvalPrefsSnapshot
import com.zval.lineups.model.ImportConflictPolicy
import com.zval.lineups.model.ImportSummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StagedZipInfo(
    val stageFile: File,
    val sourceLabel: String,
    val totalLineups: Int,
    val conflictCount: Int,
    val policy: ImportConflictPolicy = ImportConflictPolicy.KEEP_LOCAL_SKIP,
)

enum class ExportScope { ALL, CURRENT_MAP, CURRENT_AGENT }

data class SettingsUiState(
    val prefs: ZvalPrefsSnapshot = ZvalPrefsSnapshot(),
    val mapCount: Int = 0,
    val agentCount: Int = 0,
    val lineupCount: Int = 0,
    val selectedMapUuid: String? = null,
    val selectedMapName: String? = null,
    val selectedAgentUuid: String? = null,
    val selectedAgentName: String? = null,
    val storageStats: StorageStats = StorageStats(0L, 0, emptyList()),
    val isBusy: Boolean = false,
    val isRefreshingSnapshot: Boolean = false,
    val stagedZip: StagedZipInfo? = null,
    val importSummary: ImportSummary? = null,
    val message: String? = null,
) {
    val storageSummary: String
        get() {
            val mb = storageStats.totalBytes / (1024.0 * 1024.0)
            return String.format(
                Locale.US,
                "已用空间：%.1f MB（%d 个点位 · %d 孤立目录）",
                mb,
                lineupCount,
                storageStats.orphanDirs.size,
            )
        }

    val snapshotSummary: String
        get() {
            val rev = prefs.snapshotRevision.ifBlank { "内置快照" }
            return "当前快照：$rev · $mapCount 张爆破图 · $agentCount 名英雄"
        }
}

class SettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val diagLogFile: File get() = container.diagLogger.logFile

    private data class SettingsDataSnapshot(
        val prefs: ZvalPrefsSnapshot,
        val mapCount: Int,
        val agentCount: Int,
        val lineupCount: Int,
        val selectedMapUuid: String?,
        val selectedMapName: String?,
        val selectedAgentUuid: String?,
        val selectedAgentName: String?,
        val storageStats: StorageStats,
    )

    init {
        viewModelScope.launch {
            combine(
                container.preferences.prefsFlow,
                container.database.mapDao().observeAll(),
                container.database.agentDao().observeAll(),
                container.database.lineupDao().observeAll(),
            ) { prefs, maps, agents, lineups ->
                val map = maps.firstOrNull { it.uuid == prefs.selectedMapUuid } ?: maps.firstOrNull()
                val agent = agents.firstOrNull { it.uuid == prefs.selectedAgentUuid } ?: agents.firstOrNull()
                val knownUuids = lineups.map { it.uuid }.toSet()
                val stats = withContext(Dispatchers.IO) { container.mediaStorage.inspectStorage(knownUuids) }
                SettingsDataSnapshot(
                    prefs = prefs,
                    mapCount = maps.size,
                    agentCount = agents.size,
                    lineupCount = lineups.size,
                    selectedMapUuid = map?.uuid,
                    selectedMapName = map?.displayName,
                    selectedAgentUuid = agent?.uuid,
                    selectedAgentName = agent?.displayName,
                    storageStats = stats,
                )
            }.collect { snap ->
                _uiState.update { cur ->
                    cur.copy(
                        prefs = snap.prefs,
                        mapCount = snap.mapCount,
                        agentCount = snap.agentCount,
                        lineupCount = snap.lineupCount,
                        selectedMapUuid = snap.selectedMapUuid,
                        selectedMapName = snap.selectedMapName,
                        selectedAgentUuid = snap.selectedAgentUuid,
                        selectedAgentName = snap.selectedAgentName,
                        storageStats = snap.storageStats,
                    )
                }
            }
        }
    }

    fun stageImportUri(uri: Uri, displayName: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            var staged: File? = null
            runCatching {
                staged = container.zipPackTransfer.stageExternalUri(uri)
                val manifest = container.zipPackTransfer.inspectStagedZip(staged!!)
                val existingUuids = withContext(Dispatchers.IO) { container.database.lineupDao().getAllUuids().toSet() }
                val conflicts = manifest.lineups.count { it.uuid in existingUuids }
                StagedZipInfo(
                    stageFile = staged!!,
                    sourceLabel = displayName?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "点位包.zip",
                    totalLineups = manifest.lineups.size,
                    conflictCount = conflicts,
                )
            }.onSuccess { info ->
                _uiState.update { it.copy(isBusy = false, stagedZip = info) }
            }.onFailure { err ->
                staged?.delete()
                container.diagLogger.log("IMPORT_STAGE", "SAF stage failed", err)
                _uiState.update {
                    it.copy(isBusy = false, message = err.message ?: "无法解析点位包")
                }
            }
        }
    }

    fun selectImportPolicy(policy: ImportConflictPolicy) {
        _uiState.update { cur -> cur.copy(stagedZip = cur.stagedZip?.copy(policy = policy)) }
    }

    fun confirmImport() {
        val info = _uiState.value.stagedZip ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, stagedZip = null) }
            runCatching {
                container.zipPackTransfer.importStagedZip(info.stageFile, info.policy)
            }.onSuccess { summary ->
                refreshStorageStats()
                _uiState.update { it.copy(isBusy = false, importSummary = summary) }
            }.onFailure { err ->
                container.diagLogger.log("IMPORT", "Import execution failed", err)
                _uiState.update { it.copy(isBusy = false, message = "导入失败：${err.message}") }
            }
        }
    }

    fun dismissStagedImport() {
        _uiState.value.stagedZip?.stageFile?.delete()
        _uiState.update { it.copy(stagedZip = null) }
    }

    fun dismissImportSummary() = _uiState.update { it.copy(importSummary = null) }

    fun suggestedExportFileName(scope: ExportScope): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return when (scope) {
            ExportScope.ALL -> "zval_backup_$ts.zip"
            ExportScope.CURRENT_MAP -> "zval_map_${_uiState.value.selectedMapName.orEmpty().ifBlank { "current" }}_$ts.zip"
            ExportScope.CURRENT_AGENT -> "zval_agent_${_uiState.value.selectedAgentName.orEmpty().ifBlank { "current" }}_$ts.zip"
        }
    }

    fun exportPack(scope: ExportScope, destUri: Uri) {
        val cur = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            runCatching {
                val (lineups, scopeTag) = withContext(Dispatchers.IO) {
                    val dao = container.database.lineupDao()
                    when (scope) {
                        ExportScope.ALL -> dao.getAll() to "ALL"
                        ExportScope.CURRENT_MAP -> {
                            val id = cur.selectedMapUuid ?: error("请先选择地图")
                            dao.getByMap(id) to "MAP_${cur.selectedMapName ?: id}"
                        }
                        ExportScope.CURRENT_AGENT -> {
                            val id = cur.selectedAgentUuid ?: error("请先选择英雄")
                            dao.getByAgent(id) to "AGENT_${cur.selectedAgentName ?: id}"
                        }
                    }
                }
                if (lineups.isEmpty()) error("所选范围内暂无可导出的点位")
                container.zipPackTransfer.exportToUri(
                    destUri = destUri,
                    lineups = lineups,
                    snapshotRevision = cur.prefs.snapshotRevision,
                    scope = scopeTag,
                )
            }.onSuccess { result ->
                val sizeMb = String.format(Locale.US, "%.1fMB", result.sizeBytes / (1024.0 * 1024.0))
                val msg = result.warning ?: "导出成功：共 ${result.lineupCount} 条点位（$sizeMb）"
                _uiState.update { it.copy(isBusy = false, message = msg) }
            }.onFailure { err ->
                container.diagLogger.log("EXPORT", "Export failed scope=$scope", err)
                _uiState.update { it.copy(isBusy = false, message = "导出失败：${err.message}") }
            }
        }
    }

    fun refreshSnapshot() {
        if (_uiState.value.isRefreshingSnapshot) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingSnapshot = true, message = null) }
            val result = container.snapshotRepository.refreshFromNetwork()
            result.fold(
                onSuccess = { meta ->
                    _uiState.update {
                        it.copy(
                            isRefreshingSnapshot = false,
                            message = "已更新游戏数据：${meta.mapCount} 张爆破图 · ${meta.agentCount} 名英雄（已保留全部私房点位）",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRefreshingSnapshot = false,
                            message = "联网更新失败：${err.message ?: err::class.java.simpleName}（已保留本地快照）",
                        )
                    }
                },
            )
        }
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.prefs.keepScreenOn
        viewModelScope.launch { container.preferences.setKeepScreenOn(next) }
    }

    fun toggleShowCallouts() {
        val next = !_uiState.value.prefs.showMinimapCallouts
        viewModelScope.launch { container.preferences.setShowMinimapCallouts(next) }
    }

    fun cleanOrphanMedia() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            runCatching {
                val cleaned = withContext(Dispatchers.IO) {
                    val known = container.database.lineupDao().getAllUuids().toSet()
                    container.mediaStorage.cleanOrphanMedia(known)
                }
                refreshStorageStats()
                cleaned
            }.onSuccess { cleaned ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = if (cleaned > 0) "已清理 $cleaned 个孤立媒体目录" else "没有发现孤立媒体目录",
                    )
                }
            }.onFailure { err ->
                container.diagLogger.log("STORAGE", "Orphan cleanup failed", err)
                _uiState.update { it.copy(isBusy = false, message = "清理失败：${err.message}") }
            }
        }
    }

    suspend fun ensureLogFileExists(): File = withContext(Dispatchers.IO) {
        if (!diagLogFile.exists()) {
            container.diagLogger.log("DIAG", "Diagnostic log exported from SettingsScreen")
        }
        diagLogFile
    }

    fun consumeMessage() = _uiState.update { it.copy(message = null) }

    private suspend fun refreshStorageStats() {
        val stats = withContext(Dispatchers.IO) {
            val known = container.database.lineupDao().getAllUuids().toSet()
            container.mediaStorage.inspectStorage(known)
        }
        _uiState.update { it.copy(storageStats = stats) }
    }
}
