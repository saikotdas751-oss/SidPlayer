package com.sid.player

import android.app.Application
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.sid.player.data.SettingsRepository
import com.sid.player.data.SidDatabase

class SidApp : Application(), ImageLoaderFactory {
    lateinit var db: SidDatabase
        private set
    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        db = Room.databaseBuilder(this, SidDatabase::class.java, "sid_player.db").build()
        settings = SettingsRepository(this)
    }

    /** Lets Coil show a frame from video files as their thumbnail. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
}
