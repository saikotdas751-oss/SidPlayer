package com.sid.player

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.sid.player.data.*
import com.sid.player.playback.AudioEffectsController
import com.sid.player.playback.EqInfo
import com.sid.player.playback.PlaybackService
import com.sid.player.playback.SessionBus
import com.sid.player.util.Feedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerUi(
    val current: MediaFile? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<MediaFile> = emptyList(),
    val queueIndex: Int = 0,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val sid = app as SidApp
    private val db = sid.db

    val settings = sid.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _library = MutableStateFlow<List<MediaFile>>(emptyList())
    val library = _library.asStateFlow()
    private val _scanned = MutableStateFlow(false)
    val scanned = _scanned.asStateFlow()

    val favorites = db.favorites().observe().map { l -> l.map { it.mediaKey }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val history = db.history().observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlists = db.playlists().observePlaylists().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlistItems = db.playlists().observeItems().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _feedback = MutableStateFlow<Feedback?>(null)
    val feedback = _feedback.asStateFlow()
    fun clearFeedback() { _feedback.value = null }
    private fun say(msg: String, error: Boolean = false) { _feedback.value = Feedback(msg, error) }

    private val _ui = MutableStateFlow(PlayerUi())
    val ui = _ui.asStateFlow()

    private val _eq = MutableStateFlow(EqInfo())
    val eqInfo = _eq.asStateFlow()

    private val _bars = MutableStateFlow(FloatArray(0))
    val bars = _bars.asStateFlow()
    private val _visualizerOk = MutableStateFlow<Boolean?>(null)
    val visualizerOk = _visualizerOk.asStateFlow()

    private var controller: MediaController? = null
    private val byKey get() = _library.value.associateBy { it.key }

    private val sessionListener = { refreshEffects() }

    init {
        connect()
        SessionBus.listen(sessionListener)
        viewModelScope.launch {
            while (isActive) {
                controller?.let { c ->
                    if (c.isPlaying) {
                        _ui.update { it.copy(positionMs = c.currentPosition, durationMs = c.duration.coerceAtLeast(0)) }
                    }
                }
                delay(250)
            }
        }
        // Save listening position every few seconds for Continue Watching / history.
        viewModelScope.launch {
            while (isActive) {
                delay(5000)
                saveProgress()
            }
        }
        // Apply stored equalizer state whenever the audio session (re)attaches.
        viewModelScope.launch { settings.filter { it.loaded }.first(); applyStoredEffects() }
    }

    private fun fx(): AudioEffectsController? = PlaybackService.instance?.effects

    private fun connect() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            val c = try { f.get() } catch (e: Exception) { null } ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) { syncFromPlayer() }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    syncFromPlayer()
                    viewModelScope.launch { recordPlay(mediaItem?.mediaId) }
                }
            })
            syncFromPlayer()
            refreshEffects()
        }, MoreExecutors.directExecutor())
    }

    private fun syncFromPlayer() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).mapNotNull { byKey[c.getMediaItemAt(it).mediaId] }
        _ui.update {
            it.copy(
                current = byKey[c.currentMediaItem?.mediaId],
                isPlaying = c.isPlaying,
                positionMs = c.currentPosition,
                durationMs = c.duration.coerceAtLeast(0),
                shuffle = c.shuffleModeEnabled,
                repeat = c.repeatMode,
                queue = queue,
                queueIndex = c.currentMediaItemIndex,
            )
        }
    }

    // ---------- library ----------
    fun scan() {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) { MediaScanner.scan(getApplication()) }
            _library.value = files
            _scanned.value = true
            syncFromPlayer()
        }
    }

    // ---------- playback ----------
    fun playAudio(list: List<MediaFile>, start: MediaFile) {
        val c = controller ?: run { say("Player is still starting. Try again.", true); return }
        val audio = list.filter { !it.isVideo }
        val idx = audio.indexOfFirst { it.key == start.key }.coerceAtLeast(0)
        c.setMediaItems(audio.map { it.toMediaItem() }, idx, 0)
        c.prepare()
        c.play()
    }

    fun togglePlay() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() {
        controller?.let { if (it.currentPosition > 3000) it.seekTo(0) else it.seekToPreviousMediaItem() }
    }
    fun seekTo(ms: Long) { controller?.seekTo(ms); _ui.update { it.copy(positionMs = ms) } }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun playQueueIndex(i: Int) { controller?.let { it.seekTo(i, 0); it.play() } }
    fun removeFromQueue(i: Int) { controller?.removeMediaItem(i) }
    fun pauseAudioForVideo() { controller?.pause() }

    // ---------- favorites ----------
    fun toggleFavorite(f: MediaFile) = viewModelScope.launch {
        if (db.favorites().exists(f.key) > 0) {
            db.favorites().delete(f.key); say("Removed from favorites")
        } else {
            db.favorites().insert(FavoriteEntity(f.key, System.currentTimeMillis())); say("Added to favorites")
        }
    }

    // ---------- history ----------
    private suspend fun recordPlay(key: String?) {
        key ?: return
        val f = byKey[key] ?: return
        val old = db.history().get(key)
        db.history().upsert(
            HistoryEntity(key, f.isVideo, old?.positionMs ?: 0, f.durationMs, System.currentTimeMillis(), (old?.playCount ?: 0) + 1)
        )
    }

    private fun saveProgress() {
        val c = controller ?: return
        val key = c.currentMediaItem?.mediaId ?: return
        val f = byKey[key] ?: return
        if (c.duration <= 0) return
        viewModelScope.launch {
            val old = db.history().get(key)
            db.history().upsert(
                HistoryEntity(key, f.isVideo, c.currentPosition, c.duration, System.currentTimeMillis(), old?.playCount ?: 1)
            )
        }
    }

    /** Called by the video screen to store watch progress. */
    fun saveVideoProgress(f: MediaFile, pos: Long, dur: Long) = viewModelScope.launch {
        val old = db.history().get(f.key)
        db.history().upsert(HistoryEntity(f.key, true, pos, dur, System.currentTimeMillis(), (old?.playCount ?: 0) + if (old == null) 1 else 0))
    }

    fun clearHistory() = viewModelScope.launch { db.history().clear(); say("History cleared") }

    // ---------- playlists ----------
    fun createPlaylist(name: String) = viewModelScope.launch {
        val n = name.trim()
        if (n.isEmpty()) { say("Enter a playlist name", true); return@launch }
        db.playlists().insertPlaylist(PlaylistEntity(name = n, createdAt = System.currentTimeMillis()))
        say("Playlist created")
    }
    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        db.playlists().rename(id, name.trim())
    }
    fun deletePlaylist(id: Long) = viewModelScope.launch {
        db.playlists().deleteItemsOf(id); db.playlists().deletePlaylist(id); say("Playlist deleted")
    }
    fun addToPlaylist(id: Long, f: MediaFile) = viewModelScope.launch {
        if (db.playlists().hasItem(id, f.key) > 0) { say("Already in this playlist", true); return@launch }
        db.playlists().insertItem(PlaylistItemEntity(playlistId = id, mediaKey = f.key, addedAt = System.currentTimeMillis()))
        say("Added to playlist")
    }
    fun removeFromPlaylist(id: Long, f: MediaFile) = viewModelScope.launch { db.playlists().deleteItem(id, f.key) }

    // ---------- settings ----------
    fun setReducedMotion(v: Boolean) = viewModelScope.launch { sid.settings.setReducedMotion(v) }
    fun setSpin(v: Boolean) = viewModelScope.launch { sid.settings.setSpinArtwork(v) }
    fun setVisualizer(v: Boolean) = viewModelScope.launch { sid.settings.setVisualizer(v) }

    // ---------- equalizer / visualizer ----------
    fun refreshEffects() {
        _eq.value = fx()?.info() ?: EqInfo(reason = "Audio engine is not running yet. Start playing a song first.")
        applyStoredEffects()
    }

    private fun applyStoredEffects() {
        val f = fx() ?: return
        val s = settings.value
        if (!s.loaded || !f.info().available) return
        val info = f.info()
        if (s.eqLevels.size == info.bandCount && s.eqPreset < 0) s.eqLevels.forEachIndexed { b, l -> f.setBand(b, l) }
        else if (s.eqPreset in info.presets.indices) f.usePreset(s.eqPreset)
        f.setEqEnabled(s.eqEnabled)
        f.setBassStrength(s.bassStrength)
        f.setBassEnabled(s.bassEnabled)
        _eq.value = f.info()
    }

    fun setEqEnabled(on: Boolean) = viewModelScope.launch {
        fx()?.setEqEnabled(on); sid.settings.setEqEnabled(on); refreshInfoOnly()
    }
    fun selectPreset(i: Int) = viewModelScope.launch {
        fx()?.usePreset(i); sid.settings.setEqPreset(i)
        val levels = fx()?.info()?.levelsMb ?: emptyList()
        sid.settings.setEqLevels(levels)
        refreshInfoOnly()
    }
    fun setBand(band: Int, levelMb: Int) {
        fx()?.setBand(band, levelMb)
        refreshInfoOnly()
    }
    fun commitBands() = viewModelScope.launch {
        sid.settings.setEqManual(fx()?.info()?.levelsMb ?: return@launch)
    }
    fun setBassEnabled(on: Boolean) = viewModelScope.launch {
        fx()?.setBassEnabled(on); sid.settings.setBassEnabled(on)
    }
    fun setBassStrength(v: Int) { fx()?.setBassStrength(v) }
    fun commitBassStrength(v: Int) = viewModelScope.launch { sid.settings.setBassStrength(v) }
    private fun refreshInfoOnly() { fx()?.info()?.let { _eq.value = it } }

    /** Start/stop the real FFT visualizer. Only call with RECORD_AUDIO granted. */
    fun startVisualizer(bars: Int) {
        val ok = fx()?.startVisualizer(bars) { _bars.value = it } ?: false
        _visualizerOk.value = ok
    }
    fun stopVisualizer() { fx()?.stopVisualizer(); _bars.value = FloatArray(0) }

    override fun onCleared() {
        SessionBus.unlisten(sessionListener)
        saveProgress()
        controller?.release()
        super.onCleared()
    }
}
