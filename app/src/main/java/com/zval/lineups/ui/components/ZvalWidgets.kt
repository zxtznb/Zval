package com.zval.lineups.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zval.lineups.R
import com.zval.lineups.ui.theme.MinTouchTarget
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType

val PillShape = RoundedCornerShape(999.dp)

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Reference-counted FLAG_KEEP_SCREEN_ON so overlapping Lookup -> Detail navigation transitions
 * never clear the flag while the incoming screen still needs it.
 */
private object KeepScreenOnRefCount {
    private var count = 0

    fun acquire(window: Window) {
        count++
        if (count == 1) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun release(window: Window) {
        count = (count - 1).coerceAtLeast(0)
        if (count == 0) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
fun KeepScreenOnEffect(enabled: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, enabled) {
        val window = activity?.window
        if (enabled && window != null) KeepScreenOnRefCount.acquire(window)
        onDispose {
            if (enabled && window != null) KeepScreenOnRefCount.release(window)
        }
    }
}

/** 48dp square button hosting a Figma icon tile (40dp elevated tile + 22dp glyph). */
@Composable
fun ZvalIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outerSize: Dp = MinTouchTarget,
    outerColor: Color = ZvalColors.Surface,
    tileColor: Color = ZvalColors.SurfaceElevated,
    tint: Color = ZvalColors.TextPrimary,
    border: BorderStroke? = BorderStroke(1.dp, ZvalColors.BorderSubtle),
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(outerSize)
            .clip(shape)
            .background(outerColor)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Generic pill matching Figma Pill frames. */
@Composable
fun ZvalPill(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    background: Color = ZvalColors.Surface,
    borderColor: Color? = ZvalColors.BorderSubtle,
    borderWidth: Dp = 1.dp,
    textColor: Color = ZvalColors.TextSecondary,
    textStyle: TextStyle = ZvalType.Chip,
    shape: Shape = PillShape,
    horizontalPadding: Dp = 12.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(background)
            .then(if (borderColor != null) Modifier.border(borderWidth, borderColor, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = textStyle, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Component/PrimaryActionButton — valorant red, 48dp, radius 12. */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = MinTouchTarget,
    color: Color = ZvalColors.AttackRed,
    textColor: Color = ZvalColors.TextPrimary,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(if (enabled) color else ZvalColors.SurfaceElevated)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = ZvalType.Button, color = if (enabled) textColor else ZvalColors.TextSecondary, maxLines = 1)
    }
}

/** Secondary outlined button (surface fill, subtle border). */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = MinTouchTarget,
    textColor: Color = ZvalColors.TextPrimary,
    borderColor: Color = ZvalColors.BorderSubtle,
    background: Color = ZvalColors.SurfaceElevated,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = ZvalType.Chip.copy(fontSize = ZvalType.Body.fontSize), color = textColor, maxLines = 1)
    }
}

/** Component/AimFreezeButton — land gold, crosshair glyph, 48dp. */
@Composable
fun AimFreezeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = MinTouchTarget,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(ZvalColors.LandGold)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_zval_crosshair),
            contentDescription = null,
            tint = ZvalColors.Canvas,
            modifier = Modifier.size(20.dp),
        )
        Text(text = text, style = ZvalType.Button, color = ZvalColors.Canvas, maxLines = 1)
    }
}

/** Component/ActionTagChip — elevated fill with gold stroke. */
@Composable
fun ActionTagChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(PillShape)
            .background(ZvalColors.SurfaceElevated)
            .border(1.dp, ZvalColors.LandGold, PillShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text = text, style = ZvalType.Chip, color = ZvalColors.LandGold, maxLines = 1)
    }
}

@Composable
fun ZvalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = ZvalColors.BorderSubtle,
    borderWidth: Dp = 1.dp,
    radius: Dp = 14.dp,
    background: Color = ZvalColors.Surface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 15.dp, vertical = 13.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(borderWidth, borderColor, shape)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** Styled single/multi-line text input matching the Figma editor input frames. */
@Composable
fun ZvalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 44.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onFocusLost: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = ZvalType.Body.copy(color = ZvalColors.TextPrimary),
        cursorBrush = SolidColor(ZvalColors.LandGold),
        keyboardOptions = keyboardOptions,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(ZvalColors.Surface)
            .border(1.dp, ZvalColors.BorderSubtle, shape)
            .onFocusChanged { if (!it.isFocused) onFocusLost?.invoke() },
        decorationBox = { inner ->
            Box(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(text = placeholder, style = ZvalType.Body, color = ZvalColors.TextSecondary)
                }
                inner()
            }
        },
    )
}

/** Dark tactical dialog container used for import/export/confirm flows. */
@Composable
fun ZvalDialog(
    onDismissRequest: () -> Unit,
    dismissOnOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnOutside,
            dismissOnClickOutside = dismissOnOutside,
        ),
    ) {
        ZvalCard(
            modifier = Modifier.fillMaxWidth(),
            radius = 16.dp,
            contentPadding = PaddingValues(17.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** Simple confirm dialog (delete confirmation etc.). */
@Composable
fun ZvalConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text(title, style = ZvalType.CardTitle.copy(fontSize = ZvalType.HeaderTitle.fontSize))
        Text(message, style = ZvalType.Caption.copy(fontSize = ZvalType.Body.fontSize))
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryActionButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            PrimaryActionButton(
                text = confirmText,
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                color = if (destructive) ZvalColors.AttackRed else ZvalColors.StandGreen,
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = ZvalType.Chip, color = ZvalColors.TextSecondary, modifier = modifier)
}

@Composable
fun HorizontalGap(width: Dp) = Spacer(Modifier.width(width))
