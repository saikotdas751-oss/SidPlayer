package com.sid.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sid.player.data.MediaFile
import com.sid.player.ui.components.*
import com.sid.player.ui.screens.*
import com.sid.player.ui.theme.*

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Home),
    Music("Music", Icons.Rounded.MusicNote),
    Video("Video", Icons.Rounded.VideoLibrary),
    Playlists("Playlists", Icons.Rounded.QueueMusic),
}

private enum class Overlay { None, Player, Equalizer, Settings }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Root() }
    }

    private fun hasMediaPermission(): Boolean {
        val perms = mediaPermissions()
        return perms.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun mediaPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun openVideo(f: MediaFile) {
        vm.pauseAudioForVideo()
        startActivity(Intent(this, VideoPlayerActivity::class.java).apply {
            putExtra(VideoPlayerActivity.EXTRA_ID, f.id)
            putExtra(VideoPlayerActivity.EXTRA_URI, f.uri.toString())
            putExtra(VideoPlayerActivity.EXTRA_TITLE, f.title)
            putExtra(VideoPlayerActivity.EXTRA_KEY, f.key)
            putExtra(VideoPlayerActivity.EXTRA_DURATION, f.durationMs)
        })
    }

    @Composable
    private fun Root() {
        val settings by vm.settings.collectAsState()
        SidTheme(reducedMotion = settings.reducedMotion) {
            val ui by vm.ui.collectAsState()
            val library by vm.library.collectAsState()
            val scanned by vm.scanned.collectAsState()
            val favorites by vm.favorites.collectAsState()
            val history by vm.history.collectAsState()
            val playlists by vm.playlists.collectAsState()
            val items by vm.playlistItems.collectAsState()
            val feedback by vm.feedback.collectAsState()
            val eq by vm.eqInfo.collectAsState()
            val bars by vm.bars.collectAsState()
            val visOk by vm.visualizerOk.collectAsState()

            var hasPerm by remember { mutableStateOf(hasMediaPermission()) }
            var tab by rememberSaveable { mutableStateOf(Tab.Home) }
            var overlay by rememberSaveable { mutableStateOf(Overlay.None) }
            var splashDone by rememberSaveable { mutableStateOf(false) }
            var pendingAdd by remember { mutableStateOf<MediaFile?>(null) }

            val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                hasPerm = hasMediaPermission()
                if (hasPerm) vm.scan()
            }
            // The visualizer needs RECORD_AUDIO (Android requirement for the Visualizer API) and notifications on 13+.
            val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) vm.startVisualizer(32) else vm.setVisualizer(false)
            }
            LaunchedEffect(hasPerm) { if (hasPerm) vm.scan() }
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            }
            // Rescan when returning from the system picker / after the app was away.
            androidx.lifecycle.compose.LifecycleResumeEffect(hasPerm) {
                if (hasPerm) vm.scan()
                onPauseOrDispose { }
            }

            val goBack: () -> Unit = {
                when {
                    pendingAdd != null -> pendingAdd = null
                    overlay == Overlay.Equalizer -> overlay = Overlay.Player
                    overlay != Overlay.None -> overlay = Overlay.None
                    tab != Tab.Home -> tab = Tab.Home
                }
            }
            BackHandler(enabled = splashDone && (overlay != Overlay.None || tab != Tab.Home || pendingAdd != null), onBack = goBack)

            val audioLibrary = remember(library) { library.filter { !it.isVideo }.sortedBy { it.title.lowercase() } }
            val videoLibrary = remember(library) { library.filter { it.isVideo }.sortedBy { it.title.lowercase() } }
            val currentKey = ui.current?.key

            fun ensureVisualizerPermission() {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    vm.startVisualizer(32)
                } else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }

            Box(Modifier.fillMaxSize().background(SidColors.Background)) {
                if (splashDone) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        Box(Modifier.weight(1f)) {
                            AnimatedContent(
                                targetState = tab,
                                transitionSpec = {
                                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    if (settings.reducedMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                    else (fadeIn(tween(Motion.Medium)) + slideInHorizontally(tween(Motion.Medium, easing = FastOutSlowInEasing)) { it / 10 * dir }) togetherWith
                                        (fadeOut(tween(Motion.Fast)) + slideOutHorizontally(tween(Motion.Fast)) { -it / 10 * dir })
                                },
                                label = "tabs",
                            ) { t ->
                                when (t) {
                                    Tab.Home -> HomeScreen(
                                        library = library, scanned = scanned, favorites = favorites, historyKeys = history,
                                        currentKey = currentKey,
                                        onPlayAudio = { l, f -> vm.playAudio(l, f) },
                                        onPlayVideo = ::openVideo,
                                        onOpenSettings = { overlay = Overlay.Settings },
                                        onGoMusic = { tab = Tab.Music }, onGoVideo = { tab = Tab.Video },
                                        onGrant = { permLauncher.launch(mediaPermissions()) },
                                        hasPermission = hasPerm,
                                    )
                                    Tab.Music -> MusicScreen(
                                        songs = audioLibrary, scanned = scanned, currentKey = currentKey, favorites = favorites,
                                        onPlay = { vm.playAudio(audioLibrary, it) },
                                        onShuffleAll = {
                                            if (audioLibrary.isNotEmpty()) {
                                                val mixed = audioLibrary.shuffled()
                                                vm.playAudio(mixed, mixed.first())
                                            }
                                        },
                                        onFavorite = { vm.toggleFavorite(it) },
                                        onAddToPlaylist = { pendingAdd = it; tab = Tab.Playlists },
                                    )
                                    Tab.Video -> VideoScreen(
                                        videos = videoLibrary, scanned = scanned, favorites = favorites,
                                        onPlay = ::openVideo,
                                        onFavorite = { vm.toggleFavorite(it) },
                                        onAddToPlaylist = { pendingAdd = it; tab = Tab.Playlists },
                                    )
                                    Tab.Playlists -> PlaylistsScreen(
                                        playlists = playlists, items = items, library = library, currentKey = currentKey,
                                        pendingAdd = pendingAdd, onCancelPending = { pendingAdd = null },
                                        onCreate = vm::createPlaylist, onDelete = vm::deletePlaylist,
                                        onAddPending = { id -> pendingAdd?.let { vm.addToPlaylist(id, it) }; pendingAdd = null },
                                        onRemoveItem = vm::removeFromPlaylist,
                                        onPlayAudio = { l, f -> vm.playAudio(l, f) },
                                        onPlayVideo = ::openVideo,
                                    )
                                }
                            }
                        }

                        // Mini-player slides up when something is loaded.
                        AnimatedVisibility(
                            visible = ui.current != null && overlay == Overlay.None,
                            enter = slideInVertically(spring(Spring.DampingRatioLowBouncy)) { it } + fadeIn(),
                            exit = slideOutVertically(tween(Motion.Medium)) { it } + fadeOut(),
                        ) {
                            MiniPlayer(ui, vm::togglePlay, vm::next, onExpand = { overlay = Overlay.Player })
                        }
                        SidBottomBar(tab, onSelect = { tab = it }, reduced = settings.reducedMotion)
                    }

                    // Overlays: full player (slides up), equalizer and settings (slide in).
                    AnimatedVisibility(
                        visible = overlay == Overlay.Player || overlay == Overlay.Equalizer,
                        enter = slideInVertically(tween(Motion.Slow, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(Motion.Medium)),
                        exit = slideOutVertically(tween(Motion.Medium)) { it } + fadeOut(tween(Motion.Medium)),
                    ) {
                        NowPlayingScreen(
                            ui = ui, favorite = ui.current?.key in favorites, settings = settings, bars = bars, visualizerOk = visOk,
                            onClose = { overlay = Overlay.None },
                            onToggle = vm::togglePlay, onNext = vm::next, onPrev = vm::previous, onSeek = vm::seekTo,
                            onShuffle = vm::toggleShuffle, onRepeat = vm::cycleRepeat,
                            onFavorite = { ui.current?.let(vm::toggleFavorite) },
                            onEqualizer = { vm.refreshEffects(); overlay = Overlay.Equalizer },
                            onPlayQueueIndex = vm::playQueueIndex, onRemoveFromQueue = vm::removeFromQueue,
                            onStartVisualizer = { ensureVisualizerPermission() },
                            onStopVisualizer = vm::stopVisualizer,
                        )
                    }
                    AnimatedVisibility(
                        visible = overlay == Overlay.Equalizer,
                        enter = slideInHorizontally(tween(Motion.Medium)) { it } + fadeIn(),
                        exit = slideOutHorizontally(tween(Motion.Medium)) { it } + fadeOut(),
                    ) {
                        EqualizerScreen(
                            info = eq, settings = settings,
                            onBack = { overlay = Overlay.Player },
                            onEnable = vm::setEqEnabled, onPreset = vm::selectPreset,
                            onBand = vm::setBand, onBandsCommit = { vm.commitBands() },
                            onBassEnable = vm::setBassEnabled, onBassStrength = vm::setBassStrength,
                            onBassCommit = { vm.commitBassStrength(it) },
                        )
                    }
                    AnimatedVisibility(
                        visible = overlay == Overlay.Settings,
                        enter = slideInHorizontally(tween(Motion.Medium)) { it } + fadeIn(),
                        exit = slideOutHorizontally(tween(Motion.Medium)) { it } + fadeOut(),
                    ) {
                        SettingsScreen(
                            settings = settings, onBack = { overlay = Overlay.None },
                            onReduced = vm::setReducedMotion, onSpin = vm::setSpin, onVisualizer = vm::setVisualizer,
                            onClearHistory = { vm.clearHistory() },
                            onEqualizer = { vm.refreshEffects(); overlay = Overlay.Equalizer },
                        )
                    }

                    FeedbackPill(
                        feedback, vm::clearFeedback,
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp),
                    )
                }

                // Splash sits on top until the sequence finishes AND settings have really loaded.
                if (!splashDone) {
                    SplashScreen(
                        reducedMotion = settings.reducedMotion,
                        ready = settings.loaded,
                        onFinished = { splashDone = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun SidBottomBar(selected: Tab, onSelect: (Tab) -> Unit, reduced: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(SidColors.Surface).navigationBarsPadding().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val sel = t == selected
            val tint by animateColorAsState(if (sel) SidColors.Red else SidColors.TextSecondary, tween(Motion.Medium), label = "tabTint")
            Column(
                Modifier.weight(1f).fillMaxHeight().sidClickable(role = androidx.compose.ui.semantics.Role.Tab, onClick = { onSelect(t) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Indicator pill that grows in under the active tab.
                val w by androidx.compose.animation.core.animateDpAsState(
                    if (sel) 28.dp else 0.dp,
                    if (reduced) tween(1) else spring(Spring.DampingRatioMediumBouncy),
                    label = "indicator",
                )
                Box(Modifier.width(w).height(3.dp).clip(RoundedCornerShape(2.dp)).background(SidColors.Red).redGlow(sel, 6.dp, 2.dp, 0.6f))
                Spacer(Modifier.height(6.dp))
                Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(24.dp))
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
    }
}
