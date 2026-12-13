package com.notestudio.app.media

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException

/** Records to one file at a time. Only ever started by a tap. */
class VoiceRecorder {
    enum class State { IDLE, RECORDING, PAUSED }

    var state by mutableStateOf(State.IDLE)
        private set

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var banked = 0L
    private var since = 0L

    val elapsedMs: Long
        get() = banked + if (state == State.RECORDING) SystemClock.elapsedRealtime() - since else 0

    /** False when the microphone cannot be used, for example during a call. The caller holds the permission. */
    fun start(context: Context, target: File): Boolean {
        if (state != State.IDLE) return false
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioEncodingBitRate(96_000)
            next.setAudioSamplingRate(44_100)
            next.setOutputFile(target.path)
            next.prepare()
            next.start()
        } catch (e: IOException) {
            return fail(next, target)
        } catch (e: RuntimeException) {
            return fail(next, target)
        }
        recorder = next
        file = target
        banked = 0
        since = SystemClock.elapsedRealtime()
        state = State.RECORDING
        return true
    }

    private fun fail(broken: MediaRecorder, target: File): Boolean {
        broken.release()
        target.delete()
        return false
    }

    fun pause() {
        if (state != State.RECORDING) return
        recorder?.pause()
        banked = elapsedMs
        state = State.PAUSED
    }

    fun resume() {
        if (state != State.PAUSED) return
        recorder?.resume()
        since = SystemClock.elapsedRealtime()
        state = State.RECORDING
    }

    /** The recording and its length, or null when nothing usable was captured. */
    fun stop(): Pair<File, Long>? {
        val current = recorder ?: return null
        val target = file ?: return null
        val length = elapsedMs
        recorder = null
        file = null
        state = State.IDLE
        return try {
            current.stop()
            target to length
        } catch (e: RuntimeException) {
            // Stopped before any sound was written.
            target.delete()
            null
        } finally {
            current.release()
        }
    }

    fun discard() {
        stop()?.first?.delete()
    }
}

/** Plays one recording at a time. */
class AudioPlayer {
    var playing by mutableStateOf(false)
        private set

    /** The recording loaded now, playing or paused. */
    var current by mutableStateOf<String?>(null)
        private set

    private var player: MediaPlayer? = null

    val positionMs: Int get() = player?.currentPosition ?: 0

    /** Plays or pauses [id]; [bytes] is needed only when it is not loaded yet. False when it cannot be played. */
    fun toggle(id: String, bytes: ByteArray?): Boolean {
        val loaded = player
        if (current == id && loaded != null) {
            if (playing) loaded.pause() else loaded.start()
            playing = !playing
            return true
        }
        release()
        if (bytes == null) return false
        val next = MediaPlayer()
        try {
            next.setDataSource(MemorySource(bytes))
            next.prepare()
        } catch (e: IOException) {
            next.release()
            return false
        }
        next.setOnCompletionListener {
            playing = false
            it.seekTo(0)
        }
        next.start()
        player = next
        current = id
        playing = true
        return true
    }

    fun pause() {
        if (playing) player?.pause()
        playing = false
    }

    fun release() {
        player?.release()
        player = null
        current = null
        playing = false
    }
}

/** Plays from memory, so a private recording is never written out decrypted. */
private class MemorySource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val count = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }

    override fun close() = Unit
}
