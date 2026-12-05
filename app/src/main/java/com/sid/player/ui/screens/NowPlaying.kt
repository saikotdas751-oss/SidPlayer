package com.sid.player.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner as LifecycleOwnerCompat
import androidx.media3.common.Player
import com.sid.player.PlayerUi
import com.sid.player.data.AppSettings
import com.sid.player.data.MediaFile
import com.sid.player.ui.components.*
import com.sid.player.ui.theme.*
import com.sid.player.util.formatTime
import kotlin.math.PI
import kotlin.math.atan2

/** Play/pause icon that morphs: the two bars collapse into a triangle via crossfade + rotate + scale. */
@Composable
fun PlayPauseIcon(playing: Boolean, size: androidx.compose.ui.unit.Dp, tint: androidx.compose.ui.graphics.Color) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            if (reduced) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(Motion.Medium)) + scaleIn(tween(Motion.Medium), initialScale = 0.6f)) togetherWith
                (fadeOut(tween(Motion.Fast)) + scaleOut(tween(Motion.Fast), targetScale = 0.6f))
        },
        label = "playPause",
    ) { p ->
        Icon(
            if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (p) "Pause" else "Play",
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

/** Circular neon progress ring that is also draggable to seek. */
@Composable
fun CircularSeek(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val target = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    val shown = dragFraction ?: target
    val animated by animateFloatAsState(shown, tween(if (dragFraction != null) 0 else 250, easing = LinearEasing), label = "ring")
    Box(
        modifier
            .pointerInput(durationMs) {
                fun frac(o: Offset): Float {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    var a = atan2(o.y - c.y, o.x - c.x) + (PI / 2).toFloat()
                    if (a < 0) a += (2 * PI).toFloat()
                    return (a / (2 * PI).toFloat()).coerceIn(0f, 1f)
                }
                detectDragGestures(
                    onDragStart = { dragFraction = frac(it) },
                    onDrag = { change, _ -> dragFraction = frac(change.position) },
                    onDragEnd = { dragFraction?.let { onSeek((it * durationMs).toLong()) }; dragFraction = null },
                    onDragCancel = { dragFraction = null },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2 + 2.dp.toPx()
            val s = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(SidColors.Divider, 0f, 360f, false, Offset(inset, inset), s, style = Stroke(stroke, cap = StrokeCap.Round))
            // glow pass then crisp pass
            drawArc(SidColors.Glow.copy(alpha = 0.25f), -90f, 360f * animated, false, Offset(inset, inset), s, style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
            drawArc(SidColors.Red, -90f, 360f * animated, false, Offset(inset, inset), s, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val scale = remember { Animatable(1f) }
    LaunchedEffect(favorite) {
        if (favorite && !reduced) {
            scale.snapTo(0.6f)
            scale.animateTo(1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium))
        }
    }
    SidIconButton(
        if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        if (favorite) "Remove from favorites" else "Add to favorites",
        onClick,
        modifier = Modifier.scale(scale.value),
        tint = if (favorite) SidColors.Red else SidColors.TextPrimary,
        highlighted = favorite,
    )
}

@Composable
fun NowPlayingScreen(
    ui: PlayerUi,
    favorite: Boolean,
    settings: AppSettings,
    bars: FloatArray,
    visualizerOk: Boolean?,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onFavorite: () -> Unit,
    onEqualizer: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onStartVisualizer: () -> Unit,
    onStopVisualizer: () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var showQueue by remember { mutableStateOf(false) }
    val file = ui.current

    // Lifecycle: only animate/capture while the screen is actually visible.
    val owner = LifecycleOwnerCompat.current
    var visible by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) visible = true
            if (e == Lifecycle.Event.ON_PAUSE) visible = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // Real visualizer: only while visible, playing and enabled.
    val wantVis = settings.visualizerEnabled && visible && ui.isPlaying
    LaunchedEffect(wantVis) { if (wantVis) onStartVisualizer() else onStopVisualizer() }
    DisposableEffect(Unit) { onDispose { onStopVisualizer() } }

    // Slow album rotation when playing (optional, off with reduced motion).
    val rotation = remember { Animatable(0f) }
    val spin = settings.spinArtwork && !reduced && ui.isPlaying && visible
    LaunchedEffect(spin) {
        if (spin) {
            while (true) {
                rotation.animateTo(rotation.value + 360f, tween(24000, easing = LinearEasing))
                rotation.snapTo(rotation.value % 360f)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(SidColors.Background)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SidIconButton(Icons.Rounded.KeyboardArrowDown, "Close player", onClose)
                Spacer(Modifier.weight(1f))
                Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, color = SidColors.TextSecondary)
                Spacer(Modifier.weight(1f))
                SidIconButton(Icons.Rounded.Tune, "Equalizer", onEqualizer)
            }

            Spacer(Modifier.height(12.dp))

            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false), contentAlignment = Alignment.Center) {
                val ring = minOf(maxWidth, 360.dp)
                CircularSeek(ui.positionMs, ui.durationMs, onSeek, Modifier.size(ring)) {
                    AnimatedContent(
                        targetState = file,
                        transitionSpec = {
                            if (reduced) EnterTransition.None togetherWith ExitTransition.None
                            else (fadeIn(tween(Motion.Slow)) + scaleIn(tween(Motion.Slow), initialScale = 0.9f)) togetherWith fadeOut(tween(Motion.Medium))
                        },
                        label = "art",
                    ) { f ->
                        Thumb(
                            f,
                            Modifier
                                .size(ring - 36.dp)
                                .rotate(rotation.value)
                                .redGlow(enabled = ui.isPlaying, corner = (ring - 36.dp) / 2, radius = 16.dp, alpha = 0.45f),
                            corner = (ring - 36.dp) / 2,
                            px = 512,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Real FFT spectrum, or an honest message if the device/permission does not allow it.
            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
                when {
                    !settings.visualizerEnabled -> {}
                    visualizerOk == false -> Text(
                        "Visualizer unavailable on this device or permission denied",
                        style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary,
                    )
                    else -> SpectrumView(bars, Modifier.fillMaxSize())
                }
            }

            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = file,
                transitionSpec = { fadeIn(tween(Motion.Medium)) togetherWith fadeOut(tween(Motion.Fast)) },
                label = "titles",
            ) { f ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        f?.title ?: "Nothing playing", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineSmall, color = SidColors.TextPrimary, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        f?.artist ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = SidColors.TextSecondary, textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(ui.positionMs), style = MaterialTheme.typography.labelSmall, color = SidColors.TextPrimary)
                Text(formatTime(ui.durationMs), style = MaterialTheme.typography.labelSmall, color = SidColors.TextSecondary)
            }

            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                SidIconButton(Icons.Rounded.Shuffle, if (ui.shuffle) "Shuffle on" else "Shuffle off", onShuffle, highlighted = ui.shuffle)
                SidIconButton(Icons.Rounded.SkipPrevious, "Previous", onPrev, size = 56.dp)
                Box(
                    Modifier
                        .size(76.dp)
                        .redGlow(enabled = true, corner = 38.dp, radius = 16.dp, alpha = 0.55f)
                        .clip(CircleShape)
                        .background(SidColors.Red)
                        .sidClickable(onClickLabel = if (ui.isPlaying) "Pause" else "Play", onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) { PlayPauseIcon(ui.isPlaying, 40.dp, androidx.compose.ui.graphics.Color.White) }
                SidIconButton(Icons.Rounded.SkipNext, "Next", onNext, size = 56.dp)
                SidIconButton(
                    if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    when (ui.repeat) { Player.REPEAT_MODE_ONE -> "Repeat one"; Player.REPEAT_MODE_ALL -> "Repeat all"; else -> "Repeat off" },
                    onRepeat, highlighted = ui.repeat != Player.REPEAT_MODE_OFF,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (file != null) FavoriteButton(favorite, onFavorite)
                SidIconButton(Icons.Rounded.QueueMusic, "Queue", { showQueue = true }, highlighted = showQueue)
            }
            Spacer(Modifier.height(8.dp))
        }

        // Animated queue panel
        AnimatedVisibility(
            visible = showQueue,
            enter = fadeIn(tween(Motion.Medium)),
            exit = fadeOut(tween(Motion.Fast)),
        ) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f))
                    .pointerInput(Unit) { detectTapGestures { showQueue = false } }
            )
        }
        AnimatedVisibility(
            visible = showQueue,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(Motion.Slow, easing = FastOutSlowInEasing)) { it },
            exit = slideOutVertically(tween(Motion.Medium)) { it },
        ) {
            QueuePanel(ui, onClose = { showQueue = false }, onPlay = onPlayQueueIndex, onRemove = onRemoveFromQueue)
        }
    }
}

@Composable
private fun QueuePanel(ui: PlayerUi, onClose: () -> Unit, onPlay: (Int) -> Unit, onRemove: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(ui.queueIndex) { if (ui.queue.isNotEmpty()) state.scrollToItem(ui.queueIndex.coerceIn(0, ui.queue.lastIndex)) }
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.62f)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(SidColors.Surface)
            .navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("UP NEXT  ·  ${ui.queue.size}", style = MaterialTheme.typography.labelSmall, color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
            SidIconButton(Icons.Rounded.Close, "Close queue", onClose)
        }
        if (ui.queue.isEmpty()) {
            EmptyState(Icons.Rounded.QueueMusic, "Queue is empty", "Play a song to build a queue.")
        } else {
            LazyColumn(state = state, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                itemsIndexed(ui.queue, key = { i, f -> "${f.key}#$i" }) { i, f ->
                    Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                        MediaRow(f, Modifier.weight(1f), playing = i == ui.queueIndex, onClick = { onPlay(i) })
                        SidIconButton(Icons.Rounded.RemoveCircleOutline, "Remove from queue", { onRemove(i) }, size = 40.dp, tint = SidColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** Compact bar above the bottom navigation. Tapping it expands to the full player. */
@Composable
fun MiniPlayer(ui: PlayerUi, onToggle: () -> Unit, onNext: () -> Unit, onExpand: () -> Unit, modifier: Modifier = Modifier) {
    val file = ui.current ?: return
    val progress = if (ui.durationMs > 0) ui.positionMs.toFloat() / ui.durationMs else 0f
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .redGlow(enabled = ui.isPlaying, corner = 20.dp, radius = 10.dp, alpha = 0.3f)
            .clip(RoundedCornerShape(20.dp))
            .background(SidColors.Card)
            .sidClickable(onClickLabel = "Open player", onClick = onExpand),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(file, Modifier.size(44.dp), corner = 22.dp, px = 96)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(file.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = SidColors.TextPrimary)
                Text(file.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).sidClickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                PlayPauseIcon(ui.isPlaying, 28.dp, SidColors.TextPrimary)
            }
            SidIconButton(Icons.Rounded.SkipNext, "Next", onNext, size = 44.dp)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(SidColors.Divider)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(SidColors.Red))
        }
    }
}
