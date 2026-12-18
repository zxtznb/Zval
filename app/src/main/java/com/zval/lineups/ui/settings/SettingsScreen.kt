package com.zval.lineups.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zval.lineups.BuildConfig
import com.zval.lineups.R
import com.zval.lineups.ui.components.ImportConflictPolicyDialog
import com.zval.lineups.ui.components.ImportResultSummaryDialog
import com.zval.lineups.ui.components.PrimaryActionButton
import com.zval.lineups.ui.components.SecondaryActionButton
import com.zval.lineups.ui.components.ZvalCard
import com.zval.lineups.ui.components.ZvalIconButton
import com.zval.lineups.ui.components.ZvalPill
import com.zval.lineups.ui.theme.MinTouchTarget
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExportScope by remember { mutableStateOf(ExportScope.ALL) }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.stageImportUri(uri, queryDisplayName(context, uri))
        }
    }

    val exportCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportPack(pendingExportScope, uri)
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        viewModel.consumeMessage()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZvalIconButton(
                icon = R.drawable.ic_zval_back,
                contentDescription = "返回",
                onClick = onBack,
                outerSize = 44.dp,
                border = null,
            )
            Text("数据与设置", style = ZvalType.ScreenTitle)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Card 1: .zip import/export
            ZvalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_zval_zip),
                        contentDescription = null,
                        tint = ZvalColors.DefenseCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("点位包导入与双机互传 (.zip)", style = ZvalType.SectionTitle)
                }
                Text(
                    text = "快捷方式：PC 扫码下载或微信收到 .zip/.zip.1 后，直接点“用 Zval 打开”即可增量合并；也可通过下方手动选文件导入。",
                    style = ZvalType.Caption,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrimaryActionButton(
                        text = "导入 .zip 点位包",
                        enabled = !state.isBusy,
                        onClick = { importPicker.launch(arrayOf("*/*")) },
                        color = ZvalColors.DefenseCyan,
                        textColor = ZvalColors.Canvas,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryActionButton(
                        text = "一键全量备份",
                        enabled = !state.isBusy,
                        onClick = {
                            pendingExportScope = ExportScope.ALL
                            exportCreator.launch(viewModel.suggestedExportFileName(ExportScope.ALL))
                        },
                        color = ZvalColors.AttackRed,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val mapBtnText = state.selectedMapName?.let { "导出地图($it)" } ?: "导出当前地图"
                    val agentBtnText = state.selectedAgentName?.let { "导出英雄($it)" } ?: "导出当前英雄"
                    SecondaryActionButton(
                        text = mapBtnText,
                        height = 42.dp,
                        enabled = !state.isBusy && state.selectedMapUuid != null,
                        onClick = {
                            pendingExportScope = ExportScope.CURRENT_MAP
                            exportCreator.launch(viewModel.suggestedExportFileName(ExportScope.CURRENT_MAP))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = agentBtnText,
                        height = 42.dp,
                        enabled = !state.isBusy && state.selectedAgentUuid != null,
                        onClick = {
                            pendingExportScope = ExportScope.CURRENT_AGENT
                            exportCreator.launch(viewModel.suggestedExportFileName(ExportScope.CURRENT_AGENT))
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Card 2: Game base data refresh
            ZvalCard(modifier = Modifier.fillMaxWidth()) {
                Text("游戏基础数据 (valorant-api.com)", style = ZvalType.SectionTitle)
                Text(state.snapshotSummary, style = ZvalType.Caption)
                SecondaryActionButton(
                    text = if (state.isRefreshingSnapshot) "正在联网拉取新英雄与地图…" else "↻ 联网更新游戏数据（保留全部私房点位）",
                    height = MinTouchTarget,
                    enabled = !state.isRefreshingSnapshot,
                    borderColor = ZvalColors.LandGold,
                    textColor = ZvalColors.LandGold,
                    onClick = viewModel::refreshSnapshot,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Card 3: Display settings
            ZvalCard(modifier = Modifier.fillMaxWidth()) {
                Text("对局显示设置", style = ZvalType.SectionTitle)
                SettingToggleRow(
                    label = "对局查阅页与详情页保持屏幕常亮",
                    enabled = state.prefs.keepScreenOn,
                    onToggle = viewModel::toggleKeepScreenOn,
                )
                SettingToggleRow(
                    label = "小地图默认显示中文地名",
                    enabled = state.prefs.showMinimapCallouts,
                    onToggle = viewModel::toggleShowCallouts,
                )
            }

            // Card 4: Storage & diagnostic log
            ZvalCard(modifier = Modifier.fillMaxWidth()) {
                Text("存储空间与跨机排障", style = ZvalType.SectionTitle)
                Text(state.storageSummary, style = ZvalType.Caption)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = "清理孤立媒体",
                        height = 44.dp,
                        enabled = !state.isBusy,
                        onClick = viewModel::cleanOrphanMedia,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = "导出诊断日志",
                        height = 44.dp,
                        borderColor = ZvalColors.DefenseCyan,
                        textColor = ZvalColors.DefenseCyan,
                        onClick = {
                            scope.launch {
                                val file = viewModel.ensureLogFileExists()
                                shareDiagLog(context, file)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    // State 8: Conflict policy dialog
    val staged = state.stagedZip
    if (staged != null) {
        ImportConflictPolicyDialog(
            info = staged,
            onSelectPolicy = viewModel::selectImportPolicy,
            onConfirm = viewModel::confirmImport,
            onDismiss = viewModel::dismissStagedImport,
        )
    }

    // State 8: Import result summary dialog
    val summary = state.importSummary
    if (summary != null) {
        ImportResultSummaryDialog(
            summary = summary,
            confirmLabel = "完成并返回查阅",
            onDismiss = {
                viewModel.dismissImportSummary()
                onBack()
            },
        )
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = ZvalType.Body,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        ZvalPill(
            text = if (enabled) "ON" else "OFF",
            height = 30.dp,
            horizontalPadding = 14.dp,
            background = if (enabled) ZvalColors.StandGreen else ZvalColors.SurfaceElevated,
            borderColor = if (enabled) null else ZvalColors.BorderSubtle,
            textColor = if (enabled) ZvalColors.Canvas else ZvalColors.TextSecondary,
            textStyle = ZvalType.MonoKey,
            onClick = onToggle,
        )
    }
}

fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

private fun shareDiagLog(context: Context, logFile: java.io.File) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", logFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Zval 诊断日志")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享 Zval 诊断日志"))
    }.onFailure { err ->
        Toast.makeText(context, "导出日志失败：${err.message}", Toast.LENGTH_LONG).show()
    }
}
