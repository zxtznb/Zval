package com.zval.lineups

import android.content.Context
import com.zval.lineups.data.LineupRepository
import com.zval.lineups.data.db.ZvalDatabase
import com.zval.lineups.data.media.MediaStorageManager
import com.zval.lineups.data.media.SharedPlayerHolder
import com.zval.lineups.data.prefs.ZvalPreferences
import com.zval.lineups.data.remote.SnapshotRepository
import com.zval.lineups.data.remote.ValorantApiService
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.data.transfer.ZipPackTransfer
import java.io.File

/**
 * Manual dependency container shared across Application, MainActivity, and Phase 4 ViewModels.
 */
class AppContainer(appContext: Context) {
    val diagLogger: DiagLogger = DiagLogger(File(appContext.filesDir, "logs/zval_diag.log"))
    val database: ZvalDatabase = ZvalDatabase.create(appContext)
    val preferences: ZvalPreferences = ZvalPreferences(appContext)
    val mediaStorage: MediaStorageManager = MediaStorageManager(appContext)
    val playerHolder: SharedPlayerHolder = SharedPlayerHolder(appContext)
    val apiService: ValorantApiService = ValorantApiService(appContext, diagLogger)
    val snapshotRepository: SnapshotRepository = SnapshotRepository(
        context = appContext,
        database = database,
        prefs = preferences,
        apiService = apiService,
        diagLogger = diagLogger,
    )
    val lineupRepository: LineupRepository = LineupRepository(
        lineupDao = database.lineupDao(),
        customTagDao = database.customTagDao(),
        mediaStorage = mediaStorage,
    )
    val zipPackTransfer: ZipPackTransfer = ZipPackTransfer(
        context = appContext,
        database = database,
        mediaStorage = mediaStorage,
        diagLogger = diagLogger,
    )
}
