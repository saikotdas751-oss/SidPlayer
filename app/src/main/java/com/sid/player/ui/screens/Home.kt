package com.sid.player.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sid.player.data.MediaFile
import com.sid.player.ui.components.*
import com.sid.player.ui.theme.*
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary

/** Fades and lifts an item in. Index staggers the start so cards arrive one after another. */
@Composable
fun Staggered(index: Int, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            delay((index.coerceAtMost(8) * 45).toLong())
            shown = true
        }
    }
    AnimatedVisibility(
        visible = shown,
        enter = if (reduced) EnterTransition.None
        else fadeIn(tween(Motion.Slow)) + slideInVertically(tween(Motion.Slow)) { it / 8 },
    ) { content() }
}

@Composable
fun SearchBar(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val border by animateColorAsState(if (focused) SidColors.Red else SidColors.Divider, tween(Motion.Medium), label = "searchBorder")
    Row(
        modifier
            .fillMaxWidth()
            .redGlow(enabled = focused, corner = 26.dp, radius = 10.dp, alpha = 0.4f)
            .clip(RoundedCornerShape(26.dp))
            .background(SidColors.Card)
            .border(1.dp, border, RoundedCornerShape(26.dp))
            .padding(horizontal = 16.dp)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = if (focused) SidColors.Red else SidColors.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Search songs, artists, videos", color = SidColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = SidColors.TextPrimary),
                cursorBrush = SolidColor(SidColors.Red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            )
        }
        AnimatedVisibility(query.isNotEmpty(), enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
            SidIconButton(Icons.Rounded.Close, "Clear search", { onQuery("") }, size = 36.dp, tint = SidColors.TextSecondary)
        }
    }
}

@Composable
fun Carousel(title: String, items: List<MediaFile>, currentKey: String?, progress: (MediaFile) -> Float?, onPlay: (MediaFile) -> Unit) {
    if (items.isEmpty()) return
    Column {
        SectionTitle(title)
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(items, key = { it.key }) { f ->
                MediaCard(f, progress = progress(f), selected = f.key == currentKey, onClick = { onPlay(f) })
            }
        }
        Spacer(Modifier.height(26.dp))
    }
}

@Composable
fun HomeScreen(
    library: List<MediaFile>,
    scanned: Boolean,
    favorites: Set<String>,
    historyKeys: List<com.sid.player.data.HistoryEntity>,
    currentKey: String?,
    onPlayAudio: (List<MediaFile>, MediaFile) -> Unit,
    onPlayVideo: (MediaFile) -> Unit,
    onOpenSettings: () -> Unit,
    onGoMusic: () -> Unit,
    onGoVideo: () -> Unit,
    onGrant: () -> Unit,
    hasPermission: Boolean,
) {
    var query by remember { mutableStateOf("") }
    val byKey = remember(library) { library.associateBy { it.key } }
    val q = query.trim()

    val results = remember(q, library) {
        if (q.isEmpty()) emptyList()
        else library.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
    ) {
        item {
            Staggered(0) {
                Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SID PLAYER", style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 4.sp), color = SidColors.TextPrimary)
                        Text("FEEL THE SOUND. OWN THE MOMENT.", style = MaterialTheme.typography.labelSmall, color = SidColors.RedSoft)
                    }
                    SidIconButton(Icons.Rounded.Settings, "Settings", onOpenSettings)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        item {
            Staggered(1) { SearchBar(query, { query = it }, Modifier.padding(horizontal = 20.dp)) }
            Spacer(Modifier.height(22.dp))
        }

        if (!hasPermission) {
            item {
                EmptyState(
                    Icons.Rounded.MusicNote,
                    "Allow access to your media",
                    "SID PLAYER needs permission to find the music and videos on this device. Nothing leaves your phone.",
                    action = { PrimaryButton("Allow access", onGrant) },
                )
            }
            return@LazyColumn
        }

        if (q.isNotEmpty()) {
            if (results.isEmpty()) {
                item { EmptyState(Icons.Rounded.Search, "No results", "Nothing matches \"$q\".") }
            } else {
                items(results, key = { it.key }) { f ->
                    MediaRow(
                        f, Modifier.padding(horizontal = 8.dp), playing = f.key == currentKey,
                        onClick = { if (f.isVideo) onPlayVideo(f) else onPlayAudio(results, f) },
                    )
                }
            }
            return@LazyColumn
        }

        if (!scanned) {
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { ShimmerBox(Modifier.fillMaxWidth().height(64.dp)) }
                }
            }
            return@LazyColumn
        }

        if (library.isEmpty()) {
            item {
                EmptyState(Icons.Rounded.VideoLibrary, "No media found", "Add music or videos to this device and they will appear here.")
            }
            return@LazyColumn
        }

        val audio = library.filter { !it.isVideo }
        val video = library.filter { it.isVideo }
        val recentlyPlayed = historyKeys.mapNotNull { byKey[it.mediaKey] }.take(15)
        val recentlyAdded = library.sortedByDescending { it.dateAddedSec }.take(15)
        val favs = favorites.mapNotNull { byKey[it] }
        val continueWatching = historyKeys
            .filter { it.isVideo && it.positionMs > 5_000 && it.durationMs > 0 && it.positionMs < it.durationMs - 10_000 }
            .mapNotNull { h -> byKey[h.mediaKey]?.let { it to h } }
        val progressByKey = continueWatching.associate { (f, h) -> f.key to h.positionMs.toFloat() / h.durationMs }

        item {
            Staggered(2) {
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HubTile("Music", "${audio.size} songs", Icons.Rounded.MusicNote, Modifier.weight(1f), onGoMusic)
                    HubTile("Video", "${video.size} videos", Icons.Rounded.VideoLibrary, Modifier.weight(1f), onGoVideo)
                }
            }
            Spacer(Modifier.height(26.dp))
        }
        item {
            Staggered(3) {
                Carousel("Continue watching", continueWatching.map { it.first }, currentKey, { progressByKey[it.key] }) { onPlayVideo(it) }
            }
        }
        item {
            Staggered(4) {
                Carousel("Recently played", recentlyPlayed, currentKey, { null }) { if (it.isVideo) onPlayVideo(it) else onPlayAudio(recentlyPlayed.filter { x -> !x.isVideo }, it) }
            }
        }
        item {
            Staggered(5) {
                Carousel("Recently added", recentlyAdded, currentKey, { null }) { if (it.isVideo) onPlayVideo(it) else onPlayAudio(recentlyAdded.filter { x -> !x.isVideo }, it) }
            }
        }
        item {
            Staggered(6) {
                Carousel("Favorites", favs, currentKey, { null }) { if (it.isVideo) onPlayVideo(it) else onPlayAudio(favs.filter { x -> !x.isVideo }, it) }
            }
        }
    }
}

@Composable
fun HubTile(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    SidCard(modifier, onClick = onClick, corner = 20.dp) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = SidColors.Red, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SidColors.TextPrimary)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .redGlow(enabled = true, corner = 26.dp, radius = 12.dp, alpha = 0.5f)
            .clip(RoundedCornerShape(26.dp))
            .background(SidColors.Red)
            .sidClickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = androidx.compose.ui.graphics.Color.White)
    }
}
