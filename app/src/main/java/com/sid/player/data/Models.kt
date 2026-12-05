package com.sid.player.data

import android.content.ContentUris
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/** A single audio or video file found by the MediaStore scan. */
data class MediaFile(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val isVideo: Boolean,
    val dateAddedSec: Long,
) {
    /** Stable key used everywhere (Room, MediaItem ids): "a123" for audio, "v456" for video. */
    val key: String get() = (if (isVideo) "v" else "a") + id

    val artUri: Uri?
        get() = if (!isVideo && albumId > 0) {
            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
        } else null

    /** Model handed to Coil: album art for audio, a decoded frame for video. */
    val thumb: Any? get() = if (isVideo) uri else artUri
}

fun MediaFile.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(key)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artUri)
                .build()
        )
        .build()
