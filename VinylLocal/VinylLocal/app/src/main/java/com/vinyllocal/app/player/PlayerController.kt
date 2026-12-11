package com.vinyllocal.app.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.vinyllocal.app.data.Song
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerState(
    val isPlaying: Boolean = false,
    val index: Int = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val hasQueue: Boolean = false,
    val shuffle: Boolean = false,
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Envoltorio simple sobre MediaController que expone el estado como StateFlow. */
class PlayerController(private val context: Context) {

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        f.addListener({
            val c = f.get()
            controller = c
            c.addListener(listener)
            publish(c)
            pending?.invoke()
            pending = null
        }, ContextCompat.getMainExecutor(context))

        // Actualiza la posición (para mover la aguja del tocadiscos)
        scope.launch {
            while (isActive) {
                controller?.let { if (it.isPlaying) publish(it) }
                delay(250)
            }
        }
    }

    private fun publish(p: Player) {
        _state.value = PlayerState(
            isPlaying = p.isPlaying,
            index = p.currentMediaItemIndex,
            positionMs = p.currentPosition,
            durationMs = p.duration.coerceAtLeast(0L),
            hasQueue = p.mediaItemCount > 0,
            shuffle = p.shuffleModeEnabled,
        )
    }

    fun play(songs: List<Song>, startIndex: Int = 0) {
        val items = songs.map { s ->
            MediaItem.Builder()
                .setMediaId(s.id.toString())
                .setUri(s.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(s.title)
                        .setArtist(s.artist)
                        .setAlbumTitle(s.album)
                        .build()
                )
                .build()
        }
        val action = {
            controller?.apply {
                setMediaItems(items, startIndex, 0L)
                prepare()
                play()
            }
            Unit
        }
        if (controller != null) action() else pending = action
    }

    fun toggle() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }

    fun pause() { controller?.pause() }
    fun resume() { controller?.play() }

    /** Salta a una pista y a una posición exacta (soltar la aguja en medio de un surco). */
    fun seekTo(index: Int, positionMs: Long) {
        controller?.let {
            it.seekTo(index, positionMs)
            it.play()
        }
    }

    fun seekToIndex(index: Int) {
        controller?.apply {
            seekTo(index, 0L)
            play()
        }
    }

    fun release() {
        scope.cancel()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        controller = null
        future = null
    }
}
