package com.sid.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.sid.player.data.MediaFile
import com.sid.player.ui.theme.*
import com.sid.player.util.formatTime
import kotlin.math.max

/** Artwork or video frame, decoded at a small fixed size so lists never hold full-size bitmaps. */
@Composable
fun Thumb(file: MediaFile?, modifier: Modifier = Modifier, corner: Dp = 14.dp, px: Int = 256) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.clip(shape).background(SidColors.Surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (file?.isVideo == true) Icons.Rounded.Movie else Icons.Rounded.GraphicEq,
            null,
            tint = SidColors.Red.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        val model = file?.thumb
        if (model != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(model)
                    .size(CoilSize(px, px))
                    .crossfade(true)
                    .build(),
                contentDescription = file.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun MediaRow(
    file: MediaFile,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    onClick: () -> Unit,
    onMore: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .sidClickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(file, Modifier.size(52.dp), corner = 12.dp, px = 128)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
                color = if (playing) SidColors.Red else SidColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                file.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = SidColors.TextSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatTime(file.durationMs),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = SidColors.TextSecondary,
        )
        if (onMore != null) {
            SidIconButton(Icons.Rounded.MoreVert, "More options", onMore, size = 40.dp, tint = SidColors.TextSecondary)
        }
    }
}

/** Card for the horizontal carousels. */
@Composable
fun MediaCard(
    file: MediaFile,
    modifier: Modifier = Modifier,
    width: Dp = 140.dp,
    progress: Float? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .width(width)
            .sidClickable(onClick = onClick),
    ) {
        Box(Modifier.redGlow(enabled = selected, corner = 16.dp, radius = 12.dp)) {
            Thumb(
                file,
                Modifier
                    .size(width)
                    .then(if (file.isVideo) Modifier.height(width * 0.62f) else Modifier),
                corner = 16.dp,
            )
            if (progress != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SidColors.Divider)
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(SidColors.Red)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(file.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = SidColors.TextPrimary)
        Text(file.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(horizontal = 20.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
        color = SidColors.TextPrimary,
    )
}

/**
 * Bars driven by real FFT magnitudes from android.media.audiofx.Visualizer.
 * When [bars] is empty (visualizer unavailable or not permitted) it draws nothing but a flat baseline,
 * so it never pretends to represent audio it does not have.
 */
@Composable
fun SpectrumView(bars: FloatArray, modifier: Modifier = Modifier, count: Int = 32) {
    val smooth = remember(count) { FloatArray(count) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(bars) {
        for (i in 0 until count) {
            val target = if (i < bars.size) bars[i] else 0f
            smooth[i] = max(target, smooth[i] * 0.82f)
        }
        tick++
    }
    Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION") tick
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (count - 1)) / count
        for (i in 0 until count) {
            val h = max(2.dp.toPx(), smooth[i] * size.height)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(SidColors.RedSoft, SidColors.Red), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}
