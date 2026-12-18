package com.zval.lineups.ui.navigation

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zval.lineups.AppContainer
import com.zval.lineups.model.ImportSummary
import com.zval.lineups.ui.ZvalViewModelFactory
import com.zval.lineups.ui.components.ImportConflictPolicyDialog
import com.zval.lineups.ui.components.ImportResultSummaryDialog
import com.zval.lineups.ui.detail.DetailScreen
import com.zval.lineups.ui.detail.DetailViewModel
import com.zval.lineups.ui.editor.EditorScreen
import com.zval.lineups.ui.editor.EditorViewModel
import com.zval.lineups.ui.lookup.LookupScreen
import com.zval.lineups.ui.lookup.LookupViewModel
import com.zval.lineups.ui.settings.SettingsScreen
import com.zval.lineups.ui.settings.SettingsViewModel
import com.zval.lineups.ui.settings.StagedZipInfo
import com.zval.lineups.ui.settings.queryDisplayName
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ZvalRoutes {
    const val LOOKUP = "lookup"
    const val DETAIL = "detail/{uuid}"
    const val EDITOR = "editor?uuid={uuid}&mapUuid={mapUuid}&agentUuid={agentUuid}"
    const val SETTINGS = "settings"

    fun detail(uuid: String): String = "detail/${Uri.encode(uuid)}"

    fun editor(
        uuid: String? = null,
        mapUuid: String? = null,
        agentUuid: String? = null,
    ): String {
        val params = buildList {
            if (!uuid.isNullOrBlank()) add("uuid=${Uri.encode(uuid)}")
            if (!mapUuid.isNullOrBlank()) add("mapUuid=${Uri.encode(mapUuid)}")
            if (!agentUuid.isNullOrBlank()) add("agentUuid=${Uri.encode(agentUuid)}")
        }
        return if (params.isEmpty()) "editor" else "editor?${params.joinToString("&")}"
    }
}

@Composable
fun ZvalNavGraph(
    container: AppContainer,
    pendingImportUri: StateFlow<Uri?>,
    onClearPendingImportUri: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val factory = remember(appContext, container) { ZvalViewModelFactory(appContext, container) }
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    var externalStagedZip by remember { mutableStateOf<StagedZipInfo?>(null) }
    var externalImportSummary by remember { mutableStateOf<ImportSummary?>(null) }

    fun popIfNotRoot() {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    // Global external .zip intake (ACTION_VIEW / ACTION_SEND from browser download or WeChat).
    // Keyed on the StateFlow instance (not its value) so clearing pendingImportUri never cancels in-flight staging.
    LaunchedEffect(pendingImportUri) {
        pendingImportUri.collect { uri ->
            if (uri == null) return@collect
            onClearPendingImportUri()
            scope.launch {
                var staged: File? = null
                runCatching {
                    staged = container.zipPackTransfer.stageExternalUri(uri)
                    val manifest = container.zipPackTransfer.inspectStagedZip(staged!!)
                    val existingUuids = withContext(Dispatchers.IO) { container.database.lineupDao().getAllUuids().toSet() }
                    val conflicts = manifest.lineups.count { it.uuid in existingUuids }
                    StagedZipInfo(
                        stageFile = staged!!,
                        sourceLabel = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "外部点位包.zip",
                        totalLineups = manifest.lineups.size,
                        conflictCount = conflicts,
                    )
                }.onSuccess { info ->
                    val previous = externalStagedZip
                    if (previous != null && previous.stageFile != info.stageFile) {
                        withContext(Dispatchers.IO) { previous.stageFile.delete() }
                    }
                    externalStagedZip = info
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    withContext(Dispatchers.IO) { staged?.delete() }
                    container.diagLogger.log("EXTERNAL_IMPORT", "Failed staging external URI", err)
                    Toast.makeText(context, err.message ?: "无法导入所选文件", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = ZvalRoutes.LOOKUP,
    ) {
        composable(route = ZvalRoutes.LOOKUP) {
            val vm: LookupViewModel = viewModel(factory = factory.lookup())
            LookupScreen(
                viewModel = vm,
                onOpenDetail = { uuid -> navController.navigate(ZvalRoutes.detail(uuid)) },
                onOpenEditor = { mapUuid, agentUuid ->
                    navController.navigate(ZvalRoutes.editor(mapUuid = mapUuid, agentUuid = agentUuid))
                },
                onOpenSettings = { navController.navigate(ZvalRoutes.SETTINGS) },
            )
        }

        composable(
            route = ZvalRoutes.DETAIL,
            arguments = listOf(navArgument("uuid") { type = NavType.StringType }),
        ) { backStackEntry ->
            val uuid = backStackEntry.arguments?.getString("uuid").orEmpty()
            val vm: DetailViewModel = viewModel(
                key = "detail_$uuid",
                factory = factory.detail(uuid),
            )
            DetailScreen(
                viewModel = vm,
                onBack = ::popIfNotRoot,
                onEdit = { editUuid -> navController.navigate(ZvalRoutes.editor(uuid = editUuid)) },
            )
        }

        composable(
            route = ZvalRoutes.EDITOR,
            arguments = listOf(
                navArgument("uuid") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("mapUuid") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("agentUuid") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val uuid = backStackEntry.arguments?.getString("uuid")
            val mapUuid = backStackEntry.arguments?.getString("mapUuid")
            val agentUuid = backStackEntry.arguments?.getString("agentUuid")
            val vm: EditorViewModel = viewModel(
                key = "editor_${uuid ?: "new"}_${mapUuid.orEmpty()}_${agentUuid.orEmpty()}",
                factory = factory.editor(uuid, mapUuid, agentUuid),
            )
            EditorScreen(
                viewModel = vm,
                onCancel = ::popIfNotRoot,
                onSaved = { savedUuid ->
                    if (!uuid.isNullOrBlank()) {
                        popIfNotRoot()
                    } else {
                        navController.navigate(ZvalRoutes.detail(savedUuid)) {
                            popUpTo(ZvalRoutes.LOOKUP)
                        }
                    }
                },
            )
        }

        composable(route = ZvalRoutes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = factory.settings())
            SettingsScreen(
                viewModel = vm,
                onBack = ::popIfNotRoot,
            )
        }
    }

    val staged = externalStagedZip
    if (staged != null) {
        ImportConflictPolicyDialog(
            info = staged,
            onSelectPolicy = { policy -> externalStagedZip = staged.copy(policy = policy) },
            onConfirm = {
                externalStagedZip = null
                scope.launch {
                    runCatching {
                        container.zipPackTransfer.importStagedZip(staged.stageFile, staged.policy)
                    }.onSuccess { summary ->
                        externalImportSummary = summary
                    }.onFailure { err ->
                        container.diagLogger.log("EXTERNAL_IMPORT", "External import execution failed", err)
                        Toast.makeText(context, "导入失败：${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = {
                scope.launch(Dispatchers.IO) { staged.stageFile.delete() }
                externalStagedZip = null
            },
        )
    }

    val summary = externalImportSummary
    if (summary != null) {
        ImportResultSummaryDialog(
            summary = summary,
            onDismiss = {
                externalImportSummary = null
                navController.popBackStack(ZvalRoutes.LOOKUP, inclusive = false)
            },
        )
    }
}
