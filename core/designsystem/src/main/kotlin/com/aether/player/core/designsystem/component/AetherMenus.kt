package com.aether.player.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.designsystem.theme.isRefractiveGlass

// Only separate windows may sample the shell's capture. Ordinary descendants
// must never draw their own ancestor's GraphicsLayer back into itself.
val LocalMenuBackdrop = compositionLocalOf<AetherBackdropState?> { null }

@Composable
private fun MenuSurface(
    radius: Dp,
    modifier: Modifier = Modifier,
    pivot: TransformOrigin = TransformOrigin.Center,
    initialScale: Float = 0.9f,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, spring(dampingRatio = 0.83f, stiffness = 490f))
    }
    val panel = modifier.graphicsLayer {
        val p = progress.value
        transformOrigin = pivot
        scaleX = initialScale + (1f - initialScale) * p
        scaleY = scaleX
        alpha = (p * 2.5f).coerceIn(0f, 1f)
    }
    val colors = MaterialTheme.colorScheme
    if (!isLiquidGlassStyle) {
        Surface(
            modifier = panel,
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            shape = shape,
            shadowElevation = 6.dp,
            content = content,
        )
        return
    }
    val source = LocalMenuBackdrop.current ?: LocalBackdropState.current
    // Haze is scoped to a single root. Older Android versions use the same
    // translucent fallback as the dock when a detached window has no source.
    CompositionLocalProvider(LocalHazeState provides null) {
        AppleLiquidGlassBox(
            shape = shape,
            cornerRadius = radius,
            modifier = panel,
            backdropState = source,
            intensity = AetherGlassIntensity.PROMINENT,
        ) {
            // Keep small labels legible above bright artwork and busy file lists.
            Box(Modifier.clip(shape).background(colors.surface.copy(alpha = if (isRefractiveGlass) 0.12f else 0.38f))) {
                CompositionLocalProvider(LocalContentColor provides colors.onSurface) { content() }
            }
        }
    }
}

@Composable
fun AetherDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Material retains anchor positioning, focus, keyboard navigation and dismissal.
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        shape = RectangleShape,
    ) {
        MenuSurface(
            radius = 22.dp,
            modifier = Modifier.padding(horizontal = 6.dp),
            initialScale = 0.96f,
        ) {
            Column(Modifier.widthIn(min = 156.dp).padding(vertical = 6.dp), content = content)
        }
    }
}

@Composable
fun AetherSortMenuItem(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        modifier = Modifier.semantics { selected = isSelected },
        trailingIcon = if (isSelected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else null,
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AetherModalBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheet,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        dragHandle = null,
    ) {
        MenuSurface(
            radius = 30.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            pivot = TransformOrigin(0.5f, 1f),
            initialScale = 0.91f,
        ) {
            Column(Modifier.fillMaxWidth()) {
                BottomSheetDefaults.DragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))
                content()
            }
        }
    }
}

@Composable
fun AetherAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        MenuSurface(radius = 28.dp, modifier = Modifier.fillMaxWidth(), initialScale = 0.86f) {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp)) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
                Box(
                    Modifier.weight(1f, fill = false)
                        .padding(vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
