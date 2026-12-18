package com.zval.lineups.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Dark tactical palette mirrored 1:1 from the Figma Variables (page "01 · Tokens & Components").
 */
object ZvalColors {
    /** bg/canvas — main background. */
    val Canvas = Color(0xFF0F1216)

    /** bg/surface — cards and panels. */
    val Surface = Color(0xFF1A1F26)

    /** bg/surface-elevated — sheets, secondary pills, icon tiles. */
    val SurfaceElevated = Color(0xFF232A34)

    /** border/subtle — dividers and card strokes. */
    val BorderSubtle = Color(0xFF2C3542)

    /** accent/valorant-red — attack side, primary buttons, FAB. */
    val AttackRed = Color(0xFFFF4655)

    /** accent/defense-cyan — defense side, secondary tactical accent. */
    val DefenseCyan = Color(0xFF38BDF8)

    /** accent/land-gold — landing dot, wall line, aim freeze. */
    val LandGold = Color(0xFFF5A623)

    /** accent/stand-green — stand position, validation success. */
    val StandGreen = Color(0xFF2ECC71)

    /** text/primary. */
    val TextPrimary = Color(0xFFF1F5F9)

    /** text/secondary — labels and captions. */
    val TextSecondary = Color(0xFF94A3B8)

    /** Selected ability slot fill (Figma Ability/E selected state). */
    val GoldTint = Color(0xFF302614)

    /** PlayerSurface letterbox fill. */
    val PlayerBackdrop = Color(0xFF1C242E)

    /** Scrim behind dialogs and embedded subtitle chips. */
    val Scrim = Color(0xA6000000)
}
