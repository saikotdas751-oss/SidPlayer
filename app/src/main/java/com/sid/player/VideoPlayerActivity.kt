package com.sid.player

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sid.player.data.HistoryEntity
import com.sid.player.ui.components.*
import com.sid.player.ui.theme.*
import com.sid.player.util.formatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class VideoPlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_URI = "uri"
        const val EXTRA_TITLE = "title"
        const val EXTRA_KEY = "key"
        const val EXTRA_DURATION = "duration"
    }

    private var player: ExoPlayer? = null
    private lateinit var key: String
    private var duration = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val uri = Uri.parse(intent.getStringExtra(EXTRA_URI) ?: run { finish(); return })
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Video"
        key = intent.getStringExtra(EXTRA_KEY) ?: ""
        duration = intent.getLongExtra(EXTRA_DURATION, 0)
        val db = (application as SidApp).db
        val settingsRepo = (application as SidApp).settings

        val exo = ExoPlayer.Builder(this).build().also { player = it }
        exo.setMediaItem(MediaItem.Builder().setUri(uri).setMediaId(key).build())
        exo.prepare()

        // Resume where the person left off, unless they were basically finished.
        lifecycleScope.launch {
            val h = db.history().get(key)
            if (h != null && h.positionMs > 5_000 && h.durationMs > 0 && h.positionMs < h.durationMs - 10_000) exo.seekTo(h.positionMs)
            exo.playWhenReady = true
        }

        setContent {
            val s by settingsRepo.flow.collectAsState(initial = com.sid.player.data.AppSettings())
            SidTheme(reducedMotion = s.reducedMotion) {
                VideoPlayerScreen(exo, title, onBack = { finish() }, onRotate = { toggleOrientation() })
            }
        }
    }

    private fun toggleOrientation() {
        requestedOrientation = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun saveProgress() {
        val p = player ?: return
        val dur = if (p.duration > 0) p.duration else duration
        if (dur <= 0) return
        val pos = p.currentPosition
        val db = (application as SidApp).db
        // GlobalScope-free: run on a short-lived thread so it still completes while finishing.
        Thread {
            kotlinx.coroutines.runBlocking {
                val old = db.history().get(key)
                db.history().upsert(HistoryEntity(key, true, pos, dur, System.currentTimeMillis(), maxOf(1, old?.playCount ?: 1)))
            }
        }.start()
    }

    override fun onPause() {
        saveProgress()
        player?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}

@Composable
private fun VideoPlayerScreen(exo: ExoPlayer, title: String, onBack: () -> Unit, onRotate: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(exo.isPlaying) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var seekFlash by remember { mutableStateOf<Pair<Int, Int>?>(null) } // side (-1/1), seconds
    var hud by remember { mutableStateOf<Triple<Boolean, Float, Int>?>(null) } // isBrightness, fraction, tick
    var subtitles by remember { mutableStateOf(listOf<Pair<String, TrackSelectionOverride?>>()) }
    var subOn by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    // Fullscreen immersive, restored when leaving.
    DisposableEffect(Unit) {
        val c = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c.show(WindowInsetsCompat.Type.systemBars()) }
    }

    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val list = mutableListOf<Pair<String, TrackSelectionOverride?>>()
                tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.forEach { g ->
                    for (i in 0 until g.length) {
                        if (g.isTrackSupported(i)) {
                            val f = g.getTrackFormat(i)
                            list.add((f.label ?: f.language ?: "Subtitle ${list.size + 1}") to TrackSelectionOverride(g.mediaTrackGroup, i))
                        }
                    }
                }
                subtitles = list
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { notice = "Cannot play this video: ${error.errorCodeName}" }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l) }
    }

    // Progress ticker, only while the activity is visible.
    LaunchedEffect(exo) {
        while (true) {
            pos = exo.currentPosition
            dur = exo.duration.coerceAtLeast(0)
            delay(300)
        }
    }

    // Auto-hide controls after 3.5s of no interaction while playing.
    LaunchedEffect(controls, interaction, playing, showSpeed, showSubs) {
        if (controls && playing && !showSpeed && !showSubs) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(seekFlash) { if (seekFlash != null) { delay(650); seekFlash = null } }
    LaunchedEffect(hud) { if (hud != null) { delay(900); hud = null } }
    LaunchedEffect(notice) { if (notice != null) { delay(3000); notice = null } }

    // Sideload subtitle file (.srt/.vtt/.ass) with the system picker.
    val subPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            } ?: "Subtitle"
            val mime = when {
                name.endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
                name.endsWith(".ass", true) || name.endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val cur = exo.currentMediaItem ?: return@rememberLauncherForActivityResult
            val sub = MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime).setLabel(name).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
            val p = exo.currentPosition
            exo.setMediaItem(cur.buildUpon().setSubtitleConfigurations(listOf(sub)).build(), p)
            exo.prepare()
            exo.play()
            notice = "Loaded $name"
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { controls = !controls; interaction++ },
                    onDoubleTap = { o ->
                        if (locked) return@detectTapGestures
                        val left = o.x < size.width / 2
                        val delta = if (left) -10_000L else 10_000L
                        exo.seekTo((exo.currentPosition + delta).coerceIn(0, exo.duration.coerceAtLeast(0)))
                        seekFlash = (if (left) -1 else 1) to 10
                    },
                )
            }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                // Left half = brightness, right half = volume.
                var startX = 0f
                detectVerticalDragGestures(
                    onDragStart = { startX = it.x },
                    onVerticalDrag = { change, dy ->
                        val delta = -dy / size.height * 1.2f
                        if (startX < size.width / 2) {
                            val w = activity.window
                            val lp = w.attributes
                            val cur = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
                            lp.screenBrightness = (cur + delta).coerceIn(0.02f, 1f)
                            w.attributes = lp
                            hud = Triple(true, lp.screenBrightness, (hud?.third ?: 0) + 1)
                        } else {
                            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                            val n = (cur + delta).coerceIn(0f, 1f)
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, (n * max).toInt(), 0)
                            hud = Triple(false, n, (hud?.third ?: 0) + 1)
                        }
                        change.consume()
                    },
                )
            },
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    player = exo
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    subtitleView?.setApplyEmbeddedStyles(true)
                }
            },
            update = { it.resizeMode = if (fit) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM },
            modifier = Modifier.fillMaxSize(),
        )

        // Double-tap seek feedback
        seekFlash?.let { (side, secs) ->
            Box(
                Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 48.dp)
                    .clip(RoundedCornerShape(50)).background(SidColors.Red.copy(alpha = 0.85f)).padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (side < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward, null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("$secs s", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        // Brightness / volume HUD
        hud?.let { (isBright, frac, _) ->
            Column(
                Modifier.align(if (isBright) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (isBright) Icons.Rounded.WbSunny else Icons.Rounded.VolumeUp, null, tint = SidColors.Red)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.width(6.dp).height(100.dp).clip(RoundedCornerShape(3.dp)).background(SidColors.Divider), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(frac.coerceIn(0f, 1f)).background(SidColors.Red))
                }
                Spacer(Modifier.height(8.dp))
                Text("${(frac * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }

        notice?.let {
            Text(
                it, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp).clip(RoundedCornerShape(20.dp))
                    .background(SidColors.Card).padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelLarge, color = Color.White,
            )
        }

        // Animated controls
        AnimatedVisibility(visible = controls, enter = fadeIn(tween(Motion.Medium)), exit = fadeOut(tween(Motion.Medium))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                // Top bar
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SidIconButton(Icons.Rounded.ArrowBack, "Back", onBack)
                    Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.weight(1f))
                    SidIconButton(Icons.Rounded.ClosedCaption, "Subtitles", { showSubs = !showSubs; showSpeed = false; interaction++ }, highlighted = showSubs || subOn != null)
                    SidIconButton(Icons.Rounded.Speed, "Playback speed", { showSpeed = !showSpeed; showSubs = false; interaction++ }, highlighted = showSpeed || speed != 1f)
                    SidIconButton(Icons.Rounded.ScreenRotation, "Rotate screen", { onRotate(); interaction++ })
                }

                // Centre transport
                if (!locked) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    SidIconButton(Icons.Rounded.Replay10, "Back 10 seconds", { exo.seekTo((exo.currentPosition - 10_000).coerceAtLeast(0)); interaction++ }, size = 56.dp)
                    Box(
                        Modifier.size(72.dp).redGlow(true, corner = 36.dp, radius = 14.dp, alpha = 0.5f).clip(androidx.compose.foundation.shape.CircleShape).background(SidColors.Red)
                            .sidClickable(onClickLabel = if (playing) "Pause" else "Play", onClick = { if (exo.isPlaying) exo.pause() else exo.play(); interaction++ }),
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(40.dp)) }
                    SidIconButton(Icons.Rounded.Forward10, "Forward 10 seconds", { exo.seekTo((exo.currentPosition + 10_000).coerceAtMost(exo.duration.coerceAtLeast(0))); interaction++ }, size = 56.dp)
                }

                // Bottom: neon seek bar
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Slider(
                        value = drag ?: if (dur > 0) pos.toFloat() / dur else 0f,
                        onValueChange = { drag = it; interaction++ },
                        onValueChangeFinished = { drag?.let { exo.seekTo((it * dur).toLong()) }; drag = null },
                        enabled = !locked && dur > 0,
                        colors = SliderDefaults.colors(thumbColor = SidColors.Red, activeTrackColor = SidColors.Red, inactiveTrackColor = SidColors.Divider),
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${formatTime(pos)} / ${formatTime(dur)}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(1f))
                        SidIconButton(if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (locked) "Unlock controls" else "Lock controls", { locked = !locked; interaction++ }, size = 44.dp, highlighted = locked)
                        SidIconButton(if (fit) Icons.Rounded.Fullscreen else Icons.Rounded.FullscreenExit, if (fit) "Fill screen" else "Fit to screen", { fit = !fit; interaction++ }, size = 44.dp)
                    }
                }

                // Speed selector panel
                AnimatedVisibility(showSpeed, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp), enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
                    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(SidColors.Card).padding(8.dp)) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp ->
                            val sel = sp == speed
                            Box(
                                Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) SidColors.Red else Color.Transparent)
                                    .sidClickable(onClick = { speed = sp; exo.setPlaybackSpeed(sp); showSpeed = false }).padding(horizontal = 22.dp, vertical = 10.dp),
                            ) { Text("${sp}x", style = MaterialTheme.typography.labelLarge, color = Color.White) }
                        }
                    }
                }

                // Subtitle panel
                AnimatedVisibility(showSubs, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp), enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
                    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(SidColors.Card).padding(8.dp)) {
                        SubOption("Off", subOn == null) {
                            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                            subOn = null; showSubs = false
                        }
                        subtitles.forEach { (label, override) ->
                            SubOption(label, subOn == label) {
                                exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(override!!).build()
                                subOn = label; showSubs = false
                            }
                        }
                        if (subtitles.isEmpty()) Text("No subtitle tracks in this video", style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary, modifier = Modifier.padding(12.dp))
                        SubOption("Load from file…", false) { subPicker.launch(arrayOf("*/*")); showSubs = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (selected) SidColors.Red else Color.Transparent).sidClickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White) }
}
