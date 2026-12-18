package com.zval.lineups.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.zval.lineups.model.ImportConflictPolicy
import com.zval.lineups.model.ImportSummary
import com.zval.lineups.ui.settings.StagedZipInfo
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType

/**
 * State 8 (Part 1) — .zip conflict policy selection dialog, shared by SettingsScreen SAF import
 * and ZvalNavGraph global ACTION_VIEW / ACTION_SEND intake.
 */
@Composable
fun ImportConflictPolicyDialog(
    info: StagedZipInfo,
    onSelectPolicy: (ImportConflictPolicy) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text(
            text = "导入点位包 (检测到 ${info.totalLineups} 条 · 发现 ${info.conflictCount} 条已有 UUID)",
            style = ZvalType.HeaderTitle,
        )
        Text(
            text = "来源：${info.sourceLabel}（已通过魔数校验）",
            style = ZvalType.Caption,
            color = ZvalColors.StandGreen,
        )
        PolicyOptionRow(
            label = "保留本地（跳过冲突，默认安全）",
            selected = info.policy == ImportConflictPolicy.KEEP_LOCAL_SKIP,
            onClick = { onSelectPolicy(ImportConflictPolicy.KEEP_LOCAL_SKIP) },
        )
        PolicyOptionRow(
            label = "仅当导入包更新时间较新时覆盖",
            selected = info.policy == ImportConflictPolicy.OVERWRITE_IF_NEWER,
            onClick = { onSelectPolicy(ImportConflictPolicy.OVERWRITE_IF_NEWER) },
        )
        PolicyOptionRow(
            label = "强制以导入包覆盖本地记录",
            selected = info.policy == ImportConflictPolicy.FORCE_OVERWRITE,
            onClick = { onSelectPolicy(ImportConflictPolicy.FORCE_OVERWRITE) },
        )
        Spacer(Modifier.height(2.dp))
        PrimaryActionButton(
            text = "开始安全合并导入",
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryActionButton(
            text = "取消",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            height = 42.dp,
            background = ZvalColors.Surface,
            textColor = ZvalColors.TextSecondary,
        )
    }
}

@Composable
private fun PolicyOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val prefix = if (selected) "● " else "○ "
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(if (selected) ZvalColors.SurfaceElevated else ZvalColors.Canvas)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                shape = shape,
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = prefix + label,
            style = ZvalType.Chip,
            color = if (selected) ZvalColors.TextPrimary else ZvalColors.TextSecondary,
        )
    }
}

/**
 * State 8 (Part 2) — .zip import result summary dialog (added / updated / skipped / failed).
 */
@Composable
fun ImportResultSummaryDialog(
    summary: ImportSummary,
    confirmLabel: String = "完成并返回查阅",
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text("✓ 点位包导入完成", style = ZvalType.HeaderTitle, color = ZvalColors.StandGreen)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatTile("新增", summary.added, ZvalColors.StandGreen, Modifier.weight(1f))
            StatTile("更新", summary.updated, ZvalColors.DefenseCyan, Modifier.weight(1f))
            StatTile("跳过", summary.skipped, ZvalColors.LandGold, Modifier.weight(1f))
            StatTile(
                "失败",
                summary.failed,
                if (summary.failed > 0) ZvalColors.AttackRed else ZvalColors.TextSecondary,
                Modifier.weight(1f),
            )
        }
        val tip = when {
            summary.warnings.isNotEmpty() -> summary.warnings.joinToString("\n")
            summary.failed > 0 -> "有 ${summary.failed} 条点位导入失败，可前往设置页导出诊断日志查看原因。"
            else -> "提示：未发现损坏媒体，如包含新英雄请到设置页刷新游戏数据。"
        }
        Text(text = tip, style = ZvalType.Caption)
        Spacer(Modifier.height(2.dp))
        PrimaryActionButton(
            text = confirmLabel,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            color = ZvalColors.DefenseCyan,
            textColor = ZvalColors.Canvas,
        )
    }
}

@Composable
private fun StatTile(label: String, count: Int, accent: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(ZvalColors.Canvas)
            .border(1.dp, ZvalColors.BorderSubtle, shape)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(count.toString(), style = ZvalType.StatNumber, color = accent)
        Text(label, style = ZvalType.Caption)
    }
}
