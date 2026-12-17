package com.zval.lineups.data.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import java.io.File

/**
 * Single shared ExoPlayer holder to prevent MediaCodec hardware decoder exhaustion on vivo/realme devices.
 */
@OptIn(UnstableApi::class)
class SharedPlayerHolder(private val appContext: Context) {
    private var exoPlayer: ExoPlayer? = null
    private var currentPath: String? = null

    fun acquire(): ExoPlayer {
        return exoPlayer ?: ExoPlayer.Builder(appContext).build().also { player ->
            player.volume = 0f
            player.repeatMode = Player.REPEAT_MODE_ONE
            exoPlayer = player
        }
    }

    fun loadClip(file: File, autoPlay: Boolean = true): ExoPlayer {
        val player = acquire()
        if (currentPath != file.absolutePath) {
            currentPath = file.absolutePath
            player.setSeekParameters(SeekParameters.DEFAULT)
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.prepare()
        }
        player.volume = 0f
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.playWhenReady = autoPlay
        return player
    }

    fun seekExactAndPause(positionMs: Long) {
        val player = exoPlayer ?: return
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo(positionMs.coerceAtLeast(0L))
        player.pause()
    }

    fun resumeLoop() {
        val player = exoPlayer ?: return
        player.setSeekParameters(SeekParameters.DEFAULT)
        player.play()
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed.coerceIn(0.25f, 2.0f))
    }

    fun stopAndClear() {
        val player = exoPlayer ?: return
        player.stop()
        player.clearMediaItems()
        currentPath = null
    }

    fun release() {
        exoPlayer?.release()
        exoPlayer = null
        currentPath = null
    }
}
