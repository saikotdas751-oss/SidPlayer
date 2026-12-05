package com.sid.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.sid.player.data.AppSettings
import com.sid.player.data.MediaFile
import com.sid.player.data.PlaylistEntity
import com.sid.player.data.PlaylistItemEntity
import com.sid.player.ui.components.*
import com.sid.player.ui.theme.*

@Composable
fun ScreenTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.displayMedium, color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Music list, with a menu per row for favorite and add-to-playlist. */
@Composable
fun MusicScreen(
    songs: List<MediaFile>,
    scanned: Boolean,
    currentKey: String?,
    favorites: Set<String>,
    onPlay: (MediaFile) -> Unit,
    onShuffleAll: () -> Unit,
    onFavorite: (MediaFile) -> Unit,
    onAddToPlaylist: (MediaFile) -> Unit,
) {
    var menuFor by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Music") {
            if (songs.isNotEmpty()) SidIconButton(Icons.Rounded.Shuffle, "Shuffle all", onShuffleAll, tint = SidColors.Red)
        }
        when {
            !scanned -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(6) { ShimmerBox(Modifier.fillMaxWidth().height(60.dp)) } }
            songs.isEmpty() -> EmptyState(Icons.Rounded.MusicOff, "No songs found", "Music stored on this device will appear here.")
            else -> LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                items(songs, key = { it.key }) { f ->
                    Column(Modifier.animateItem()) {
                        MediaRow(f, playing = f.key == currentKey, onClick = { onPlay(f) },
                            onMore = { menuFor = if (menuFor == f.key) null else f.key })
                        AnimatedVisibility(
                            visible = menuFor == f.key,
                            enter = expandVertically(tween(Motion.Medium)) + fadeIn(),
                            exit = shrinkVertically(tween(Motion.Fast)) + fadeOut(),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(start = 76.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Chip(if (f.key in favorites) "Unfavorite" else "Favorite", if (f.key in favorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) { onFavorite(f); menuFor = null }
                                Chip("Add to playlist", Icons.Rounded.PlaylistAdd) { onAddToPlaylist(f); menuFor = null }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(SidColors.Card).sidClickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = SidColors.Red, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = SidColors.TextPrimary)
    }
}

@Composable
fun VideoScreen(
    videos: List<MediaFile>,
    scanned: Boolean,
    favorites: Set<String>,
    onPlay: (MediaFile) -> Unit,
    onFavorite: (MediaFile) -> Unit,
    onAddToPlaylist: (MediaFile) -> Unit,
) {
    var menuFor by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Video")
        when {
            !scanned -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(5) { ShimmerBox(Modifier.fillMaxWidth().height(60.dp)) } }
            videos.isEmpty() -> EmptyState(Icons.Rounded.VideocamOff, "No videos found", "Videos stored on this device will appear here.")
            else -> LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                items(videos, key = { it.key }) { f ->
                    Column(Modifier.animateItem()) {
                        MediaRow(f, onClick = { onPlay(f) }, onMore = { menuFor = if (menuFor == f.key) null else f.key })
                        AnimatedVisibility(
                            visible = menuFor == f.key,
                            enter = expandVertically(tween(Motion.Medium)) + fadeIn(),
                            exit = shrinkVertically(tween(Motion.Fast)) + fadeOut(),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(start = 76.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Chip(if (f.key in favorites) "Unfavorite" else "Favorite", if (f.key in favorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) { onFavorite(f); menuFor = null }
                                Chip("Add to playlist", Icons.Rounded.PlaylistAdd) { onAddToPlaylist(f); menuFor = null }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    items: List<PlaylistItemEntity>,
    library: List<MediaFile>,
    currentKey: String?,
    pendingAdd: MediaFile?,
    onCancelPending: () -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onAddPending: (Long) -> Unit,
    onRemoveItem: (Long, MediaFile) -> Unit,
    onPlayAudio: (List<MediaFile>, MediaFile) -> Unit,
    onPlayVideo: (MediaFile) -> Unit,
) {
    val byKey = remember(library) { library.associateBy { it.key } }
    var expanded by remember { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Playlists") {
            SidIconButton(Icons.Rounded.Add, "New playlist", { creating = !creating }, tint = SidColors.Red, highlighted = creating)
        }
        if (pendingAdd != null) {
            Row(
                Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SidColors.Card).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pick a playlist for \"${pendingAdd.title}\"", style = MaterialTheme.typography.bodySmall, color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
                SidIconButton(Icons.Rounded.Close, "Cancel", onCancelPending, size = 36.dp)
            }
            Spacer(Modifier.height(8.dp))
        }
        AnimatedVisibility(creating, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(SidColors.Card).padding(horizontal = 14.dp, vertical = 14.dp)) {
                    if (name.isEmpty()) Text("Playlist name", color = SidColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(name, { name = it }, singleLine = true, cursorBrush = SolidColor(SidColors.Red),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = SidColors.TextPrimary), modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.width(10.dp))
                PrimaryButton("Create", { onCreate(name); name = ""; creating = false })
            }
        }
        if (playlists.isEmpty()) {
            EmptyState(Icons.Rounded.QueueMusic, "No playlists yet", "Tap + to create your first playlist.")
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(playlists, key = { it.id }) { p ->
                    val files = items.filter { it.playlistId == p.id }.mapNotNull { byKey[it.mediaKey] }
                    SidCard(Modifier.fillMaxWidth().animateItem(), selected = expanded == p.id, corner = 18.dp) {
                        Column {
                            Row(
                                Modifier.fillMaxWidth()
                                    .sidClickable(onClick = { if (pendingAdd != null) onAddPending(p.id) else expanded = if (expanded == p.id) null else p.id })
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.QueueMusic, null, tint = SidColors.Red)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium, color = SidColors.TextPrimary)
                                    Text("${files.size} items", style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
                                }
                                SidIconButton(Icons.Rounded.DeleteOutline, "Delete playlist", { onDelete(p.id) }, size = 40.dp, tint = SidColors.TextSecondary)
                            }
                            AnimatedVisibility(expanded == p.id, enter = expandVertically(tween(Motion.Medium)) + fadeIn(), exit = shrinkVertically(tween(Motion.Fast)) + fadeOut()) {
                                Column(Modifier.padding(bottom = 8.dp)) {
                                    if (files.isEmpty()) {
                                        Text("Empty. Use the menu on any song or video to add it here.", style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary, modifier = Modifier.padding(16.dp))
                                    }
                                    files.forEach { f ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            MediaRow(f, Modifier.weight(1f), playing = f.key == currentKey,
                                                onClick = { if (f.isVideo) onPlayVideo(f) else onPlayAudio(files.filter { !it.isVideo }, f) })
                                            SidIconButton(Icons.Rounded.RemoveCircleOutline, "Remove from playlist", { onRemoveItem(p.id, f) }, size = 40.dp, tint = SidColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onReduced: (Boolean) -> Unit,
    onSpin: (Boolean) -> Unit,
    onVisualizer: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onEqualizer: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(SidColors.Background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SidIconButton(Icons.Rounded.ArrowBack, "Back", onBack)
            Text("SETTINGS", style = MaterialTheme.typography.displayMedium, color = SidColors.TextPrimary)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingRow("Reduce motion", "Shortens the intro and turns off decorative animation.", settings.reducedMotion, onReduced)
            SettingRow("Rotate album art", "Slowly spins artwork while music plays.", settings.spinArtwork && !settings.reducedMotion, onSpin, enabled = !settings.reducedMotion)
            SettingRow("Audio visualizer", "Real spectrum from the audio output. Needs microphone-style audio permission.", settings.visualizerEnabled, onVisualizer)
            SidCard(Modifier.fillMaxWidth(), corner = 16.dp, onClick = onEqualizer) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Equalizer", style = MaterialTheme.typography.titleSmall, color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, null, tint = SidColors.TextSecondary)
                }
            }
            SidCard(Modifier.fillMaxWidth(), corner = 16.dp, onClick = onClearHistory) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Clear playback history", style = MaterialTheme.typography.titleSmall, color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.DeleteOutline, null, tint = SidColors.TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("100% AD-FREE EXPERIENCE.", style = MaterialTheme.typography.labelSmall, color = SidColors.RedSoft)
        }
    }
}

@Composable
private fun SettingRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    SidCard(Modifier.fillMaxWidth(), corner = 16.dp) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = SidColors.TextPrimary)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
            }
            Spacer(Modifier.width(12.dp))
            SidSwitch(checked, onChange, enabled = enabled)
        }
    }
}
