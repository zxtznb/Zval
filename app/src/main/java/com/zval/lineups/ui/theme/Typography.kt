package com.zval.lineups.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Minimum touch target for primary controls (40cm desk-stand blind operation). */
val MinTouchTarget = 48.dp

/**
 * Figma specifies Noto Sans SC + JetBrains Mono. Chinese ROMs ship Noto Sans CJK / vendor CJK
 * as the system sans font, so [FontFamily.Default] renders Noto-equivalent glyphs without
 * bundling a 10MB+ font; numeric readouts use the system monospace family.
 */
private val Sans = FontFamily.Default
private val Mono = FontFamily.Monospace

object ZvalType {
    /** Screen titles (数据与设置 / 录入新点位). */
    val ScreenTitle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ZvalColors.TextPrimary)

    /** Detail header title. */
    val HeaderTitle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ZvalColors.TextPrimary)

    /** Card titles / lock bar values. */
    val CardTitle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ZvalColors.TextPrimary)

    /** Section headings inside settings cards. */
    val SectionTitle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ZvalColors.TextPrimary)

    /** Mnemonic note (口诀) — large bold for 40cm reading distance. */
    val Mnemonic = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 23.sp, color = ZvalColors.TextPrimary)

    val Body = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, color = ZvalColors.TextPrimary)

    val Button = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ZvalColors.TextPrimary)

    /** Pills / action chips. */
    val Chip = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = ZvalColors.TextPrimary)

    val ChipSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = ZvalColors.TextPrimary)

    val Caption = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 11.sp, color = ZvalColors.TextSecondary)

    val Label = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 10.sp, color = ZvalColors.TextSecondary)

    /** Minimap callout labels. */
    val Callout = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 10.sp, color = ZvalColors.TextPrimary)

    /** Ability key hints (C/Q/E/X) and timestamps. */
    val MonoKey = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = ZvalColors.TextSecondary)

    val MonoValue = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = ZvalColors.TextSecondary)

    val StatNumber = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = ZvalColors.TextPrimary)
}

val ZvalMaterialTypography = Typography(
    titleLarge = ZvalType.ScreenTitle,
    titleMedium = ZvalType.HeaderTitle,
    titleSmall = ZvalType.CardTitle,
    bodyLarge = ZvalType.Body.copy(fontSize = 15.sp),
    bodyMedium = ZvalType.Body,
    bodySmall = ZvalType.Caption,
    labelLarge = ZvalType.Button,
    labelMedium = ZvalType.Chip,
    labelSmall = ZvalType.ChipSmall,
)
