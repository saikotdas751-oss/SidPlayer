package com.sid.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

/** Reads the device's audio and video library from MediaStore. */
object MediaScanner {

    fun scan(context: Context): List<MediaFile> = scanAudio(context) + scanVideo(context)

    private fun clean(value: String?, fallback: String): String =
        if (value.isNullOrBlank() || value == "<unknown>") fallback else value

    private fun scanAudio(context: Context): List<MediaFile> {
        val out = ArrayList<MediaFile>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = "${MediaStore.Audio.Media.DURATION} >= 20000 AND " +
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0"
        try {
            context.contentResolver.query(collection, projection, selection, null, null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    out.add(
                        MediaFile(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            title = clean(c.getString(iTitle), "Unknown title"),
                            artist = clean(c.getString(iArtist), "Unknown artist"),
                            album = clean(c.getString(iAlbum), "Unknown album"),
                            albumId = c.getLong(iAlbumId),
                            durationMs = c.getLong(iDur),
                            isVideo = false,
                            dateAddedSec = c.getLong(iDate),
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // Permission revoked while scanning: return what we have.
        }
        return out
    }

    private fun scanVideo(context: Context): List<MediaFile> {
        val out = ArrayList<MediaFile>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_ADDED,
        )
        try {
            context.contentResolver.query(collection, projection, null, null, null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val iBucket = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val folder = clean(c.getString(iBucket), "Videos")
                    out.add(
                        MediaFile(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            title = clean(c.getString(iTitle), "Untitled video"),
                            artist = folder,
                            album = folder,
                            albumId = 0,
                            durationMs = c.getLong(iDur),
                            isVideo = true,
                            dateAddedSec = c.getLong(iDate),
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // Permission revoked while scanning.
        }
        return out
    }
}
