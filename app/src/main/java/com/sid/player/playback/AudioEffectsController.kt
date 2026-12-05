package com.sid.player.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.util.Log

/** What the device really supports. The UI shows exactly this, nothing invented. */
data class EqInfo(
    val available: Boolean = false,
    val bandCount: Int = 0,
    val minLevelMb: Int = 0,
    val maxLevelMb: Int = 0,
    val centerFreqHz: List<Int> = emptyList(),
    val presets: List<String> = emptyList(),
    val levelsMb: List<Int> = emptyList(),
    val bassBoostAvailable: Boolean = false,
    val bassBoostStrengthSupported: Boolean = false,
    val visualizerAvailable: Boolean = false,
    val reason: String? = null,
)

/**
 * Wraps the platform Equalizer, BassBoost and Visualizer, attached to the ExoPlayer audio session.
 * Every call is guarded: many devices lack some effects, and effects can throw when the session changes.
 */
class AudioEffectsController {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var visualizer: Visualizer? = null
    private var sessionId = 0

    fun info(): EqInfo {
        val e = eq
        return EqInfo(
            available = e != null,
            bandCount = e?.numberOfBands?.toInt() ?: 0,
            minLevelMb = e?.bandLevelRange?.getOrNull(0)?.toInt() ?: 0,
            maxLevelMb = e?.bandLevelRange?.getOrNull(1)?.toInt() ?: 0,
            centerFreqHz = e?.let { eq -> (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 } } ?: emptyList(),
            presets = e?.let { eq -> (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) } } ?: emptyList(),
            levelsMb = e?.let { eq -> (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() } } ?: emptyList(),
            bassBoostAvailable = bass != null,
            bassBoostStrengthSupported = bass?.strengthSupported ?: false,
            visualizerAvailable = visualizer != null,
            reason = if (e == null) "This device does not provide an equalizer for the current audio session." else null,
        )
    }

    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == sessionId) return
        release()
        sessionId = audioSessionId
        eq = try { Equalizer(0, audioSessionId) } catch (t: Throwable) { Log.w(TAG, "Equalizer unavailable", t); null }
        bass = try { BassBoost(0, audioSessionId) } catch (t: Throwable) { Log.w(TAG, "BassBoost unavailable", t); null }
    }

    fun setEqEnabled(on: Boolean) {
        try { eq?.enabled = on } catch (t: Throwable) { Log.w(TAG, "eq enable", t) }
    }

    fun usePreset(index: Int) {
        try { eq?.usePreset(index.toShort()) } catch (t: Throwable) { Log.w(TAG, "preset", t) }
    }

    fun setBand(band: Int, levelMb: Int) {
        try { eq?.setBandLevel(band.toShort(), levelMb.toShort()) } catch (t: Throwable) { Log.w(TAG, "band", t) }
    }

    fun setBassEnabled(on: Boolean) {
        try { bass?.enabled = on } catch (t: Throwable) { Log.w(TAG, "bass enable", t) }
    }

    fun setBassStrength(strength: Int) {
        try { if (bass?.strengthSupported == true) bass?.setStrength(strength.coerceIn(0, 1000).toShort()) } catch (t: Throwable) { Log.w(TAG, "bass strength", t) }
    }

    /**
     * Starts the platform Visualizer on the player's audio session and reports real FFT magnitudes.
     * Needs RECORD_AUDIO. Returns false when it cannot run, so the UI can say so instead of faking bars.
     */
    fun startVisualizer(bars: Int, onBars: (FloatArray) -> Unit): Boolean {
        stopVisualizer()
        if (sessionId == 0) return false
        return try {
            val v = Visualizer(sessionId)
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            val rate = (Visualizer.getMaxCaptureRate() / 2).coerceAtMost(20000)
            val out = FloatArray(bars)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft == null) return
                    // fft layout: [dc, nyquist, re1, im1, re2, im2, ...]
                    val bins = (fft.size / 2) - 1
                    if (bins <= 0) return
                    // Log-ish spacing: low bars use few bins, high bars many.
                    var start = 1
                    for (b in 0 until bars) {
                        val end = (Math.pow((b + 1).toDouble() / bars, 2.0) * bins).toInt().coerceIn(start, bins)
                        var peak = 0f
                        for (k in start..end) {
                            val re = fft[2 * k].toInt()
                            val im = fft[2 * k + 1].toInt()
                            val mag = Math.hypot(re.toDouble(), im.toDouble()).toFloat() / 181f
                            if (mag > peak) peak = mag
                        }
                        out[b] = peak.coerceIn(0f, 1f)
                        start = (end + 1).coerceAtMost(bins)
                    }
                    onBars(out.copyOf())
                }
            }, rate, false, true)
            v.enabled = true
            visualizer = v
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Visualizer unavailable", t)
            visualizer = null
            false
        }
    }

    fun stopVisualizer() {
        try { visualizer?.enabled = false; visualizer?.release() } catch (_: Throwable) {}
        visualizer = null
    }

    fun release() {
        stopVisualizer()
        try { eq?.release() } catch (_: Throwable) {}
        try { bass?.release() } catch (_: Throwable) {}
        eq = null; bass = null; sessionId = 0
    }

    private companion object { const val TAG = "SidFx" }
}
