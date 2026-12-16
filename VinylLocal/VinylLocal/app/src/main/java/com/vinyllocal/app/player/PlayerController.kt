package com.vinyllocal.app.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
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
    val audioInfo: String? = null,   // p. ej. "FLAC · 44.1 kHz"
    val skipped: Int = 0,            // cuántas pistas se saltaron por error
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Envoltorio simple sobre MediaController que expone el estado como StateFlow. */
class PlayerController(private val context: Context) {

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null
    private var skipped = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)

        override fun onPlayerError(error: PlaybackException) {
            skipped++
            controller?.let { publish(it) }
        }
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
            audioInfo = audioInfo(p),
            skipped = skipped,
        )
    }

    /** Etiqueta con el formato real de la pista: "FLAC · 44.1 kHz", "MP3 · 320 kbps · 44.1 kHz"… */
    private fun audioInfo(p: Player): String? {
        val group = p.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 && it.isSelected }
            ?: return null
        val f = group.getTrackFormat(0)
        val mime = f.sampleMimeType ?: return null
        val name = when (mime) {
            "audio/mpeg", "audio/mpeg-L2" -> "MP3"
            "audio/flac" -> "FLAC"
            "audio/raw" -> "WAV"
            "audio/mp4a-latm" -> "AAC"
            "audio/vorbis" -> "OGG"
            "audio/opus" -> "OPUS"
            "audio/alac" -> "ALAC"
            else -> mime.substringAfter('/').uppercase()
        }
        val parts = mutableListOf(name)
        val lossy = name == "MP3" || name == "AAC" || name == "OGG" || name == "OPUS"
        if (lossy && f.bitrate > 0) parts += "${f.bitrate / 1000} kbps"
        if (name == "WAV") {
            when (f.pcmEncoding) {
                C.PCM_ENCODING_16BIT -> parts += "16 bit"
                C.PCM_ENCODING_24BIT -> parts += "24 bit"
                C.PCM_ENCODING_32BIT -> parts += "32 bit"
                C.PCM_ENCODING_FLOAT -> parts += "32 bit float"
            }
        }
        if (f.sampleRate > 0) {
            val khz = f.sampleRate / 1000.0
            parts += (if (f.sampleRate % 1000 == 0) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz))
        }
        return parts.joinToString(" · ")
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
