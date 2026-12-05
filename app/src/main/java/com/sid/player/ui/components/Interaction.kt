package com.sid.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sid.player.ui.theme.LocalReducedMotion
import com.sid.player.ui.theme.Motion
import com.sid.player.ui.theme.SidColors
import com.sid.player.util.Feedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Soft red glow behind a rounded shape. Drawn once, no blur, so it stays cheap on AMOLED. */
fun Modifier.redGlow(
    enabled: Boolean,
    radius: Dp = 18.dp,
    corner: Dp = 16.dp,
    alpha: Float = 0.35f,
): Modifier = if (!enabled) this else this.drawBehind {
    val r = radius.toPx()
    val c = corner.toPx()
    val steps = 5
    for (i in steps downTo 1) {
        val f = i / steps.toFloat()
        drawRoundRect(
            color = SidColors.Glow.copy(alpha = alpha * (1f - f) * 0.5f + 0.02f),
            topLeft = Offset(-r * f, -r * f),
            size = androidx.compose.ui.geometry.Size(size.width + 2 * r * f, size.height + 2 * r * f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(c + r * f),
        )
    }
}

/**
 * Clickable with a press-scale and a neon-red ripple-like flash.
 * Every tappable thing in the app should use this so feedback is identical everywhere.
 */
fun Modifier.sidClickable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    val flash by animateFloatAsState(
        targetValue = if (pressed) 0.16f else 0f,
        animationSpec = tween(Motion.Fast),
        label = "flash",
    )
    this
        .scale(scale)
        .drawBehind { drawRect(SidColors.Red.copy(alpha = flash)) }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
}

@Composable
fun SidIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = SidColors.TextPrimary,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(size)
            .redGlow(enabled = highlighted, radius = 10.dp, corner = size / 2, alpha = 0.5f)
            .androidxClip(CircleShape)
            .sidClickable(enabled = enabled, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) (if (highlighted) SidColors.Red else tint) else SidColors.TextSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

private fun Modifier.androidxClip(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.graphicsLayer { this.shape = shape; clip = true }

/** Card that glows red when selected. */
@Composable
fun SidCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    corner: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val border by animateColorAsState(
        if (selected) SidColors.Red else SidColors.Divider,
        tween(Motion.Medium),
        label = "cardBorder",
    )
    val shape = RoundedCornerShape(corner)
    val base = modifier
        .redGlow(enabled = selected, corner = corner)
        .androidxClip(shape)
        .background(SidColors.Card)
        .border(BorderStroke(1.dp, border), shape)
    Box(if (onClick != null) base.sidClickable(role = Role.Button, onClick = onClick) else base) { content() }
}

/** Animated switch used in Settings and the equalizer. */
@Composable
fun SidSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val track by animateColorAsState(if (checked) SidColors.Red else SidColors.Divider, tween(Motion.Medium), label = "track")
    val thumbX by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "thumb",
    )
    Box(
        modifier
            .width(52.dp)
            .height(30.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .redGlow(enabled = checked && enabled, radius = 8.dp, corner = 15.dp, alpha = 0.45f)
            .androidxClip(RoundedCornerShape(15.dp))
            .background(track)
            .pointerInput(enabled, checked) {
                if (enabled) detectTapGestures { onChange(!checked) }
            }
            .padding(3.dp)
    ) {
        Box(
            Modifier
                .graphicsLayer { translationX = thumbX * 22.dp.toPx() }
                .size(24.dp)
                .androidxClip(CircleShape)
                .background(Color.White)
        )
    }
}

/** Shimmer placeholder while the library is loading. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, corner: Dp = 14.dp) {
    val reduced = LocalReducedMotion.current
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX",
    )
    Box(
        modifier
            .androidxClip(RoundedCornerShape(corner))
            .background(SidColors.Card)
            .drawBehind {
                if (!reduced) {
                    val w = size.width
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, SidColors.Red.copy(alpha = 0.10f), Color.Transparent),
                            startX = x * w - w * 0.4f,
                            endX = x * w + w * 0.4f,
                        )
                    )
                }
            }
    )
}

/** Animated empty state with a pulsing icon. */
@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val reduced = LocalReducedMotion.current
    val t = rememberInfiniteTransition(label = "empty")
    val pulse by t.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulse",
    )
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(84.dp)
                .scale(if (reduced) 1f else pulse)
                .redGlow(enabled = true, radius = 16.dp, corner = 42.dp, alpha = 0.4f)
                .androidxClip(CircleShape)
                .background(SidColors.Card),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = SidColors.Red, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = SidColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = SidColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

/** Small animated pill used for success and error feedback. Auto-dismisses. */
@Composable
fun FeedbackPill(feedback: Feedback?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val visible = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(feedback) {
        if (feedback != null) {
            visible.snapTo(0f)
            visible.animateTo(1f, tween(if (reduced) 1 else Motion.Medium))
            delay(2200)
            visible.animateTo(0f, tween(if (reduced) 1 else Motion.Medium))
            onDismiss()
        }
    }
    if (feedback != null) {
        Row(
            modifier
                .graphicsLayer {
                    alpha = visible.value
                    translationY = (1f - visible.value) * 24.dp.toPx()
                }
                .redGlow(enabled = !feedback.isError, radius = 10.dp, corner = 24.dp, alpha = 0.3f)
                .androidxClip(RoundedCornerShape(24.dp))
                .background(SidColors.Card)
                .border(1.dp, if (feedback.isError) Color(0xFFFF6B6B) else SidColors.Red, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (feedback.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                null,
                tint = if (feedback.isError) Color(0xFFFF6B6B) else SidColors.Success,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(feedback.message, color = SidColors.TextPrimary, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
        }
    }
}
