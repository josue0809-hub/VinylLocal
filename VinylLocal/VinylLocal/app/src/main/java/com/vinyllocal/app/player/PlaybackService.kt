package com.vinyllocal.app.player

import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.android.gms.cast.framework.CastContext
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vinyllocal.app.cast.CastSupport
import com.vinyllocal.app.cast.LocalMediaServer
import java.util.concurrent.Executors

/**
 * Mantiene la música sonando con la pantalla apagada + notificación.
 * - Si un archivo no se puede reproducir, salta solo a la siguiente pista.
 * - Si hay una sesión de Chromecast, pasa la reproducción al Chromecast (y vuelve al terminar).
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private lateinit var exo: ExoPlayer
    private var cast: CastPlayer? = null
    private lateinit var server: LocalMediaServer

    /** mediaId -> ítem original con la URI local (para volver del Chromecast al teléfono). */
    private val local = HashMap<String, MediaItem>()

    private val callback = object : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            mediaItems.forEach { local[it.mediaId] = it }
            val out = if (mediaSession.player === cast) toCastItems(mediaItems) else mediaItems
            return Futures.immediateFuture(out.toMutableList())
        }
    }

    override fun onCreate() {
        super.onCreate()
        server = LocalMediaServer(this)
        exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar audífonos
            .build()

        // Archivo dañado o formato no soportado: pasa a la siguiente pista
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (exo.hasNextMediaItem()) {
                    exo.seekToNextMediaItem()
                    exo.prepare()
                    exo.play()
                }
            }
        })

        session = MediaSession.Builder(this, exo).setCallback(callback).build()
        initCast()
    }

    // ---------------- Chromecast ----------------

    private fun initCast() {
        if (!CastSupport.isSupported(this)) return
        runCatching {
            CastContext.getSharedInstance(this, Executors.newSingleThreadExecutor())
                .addOnSuccessListener { ctx ->
                    val cp = CastPlayer(ctx)
                    cp.setSessionAvailabilityListener(object : SessionAvailabilityListener {
                        override fun onCastSessionAvailable() { switchTo(cp) }
                        override fun onCastSessionUnavailable() { switchTo(exo) }
                    })
                    cast = cp
                    if (cp.isCastSessionAvailable) switchTo(cp)
                }
        }
    }

    /** Pasa la cola, la posición y el estado de un reproductor al otro. */
    private fun switchTo(target: Player) {
        val s = session ?: return
        val current = s.player
        if (current === target) return

        if (target === cast) {
            server.start()
            if (server.baseUrl() == null) return      // sin Wi-Fi: se queda en el teléfono
        }

        val items = (0 until current.mediaItemCount).map { current.getMediaItemAt(it) }
        val index = current.currentMediaItemIndex.coerceAtLeast(0)
        val position = current.currentPosition
        val playing = current.playWhenReady
        current.stop()
        s.player = target

        if (items.isNotEmpty()) {
            val mapped = if (target === cast) {
                items.forEach { local.putIfAbsent(it.mediaId, it) }
                toCastItems(items)
            } else {
                items.map { local[it.mediaId] ?: it }
            }
            target.setMediaItems(mapped, index, position)
            target.playWhenReady = playing
            target.prepare()
        }
        if (target !== cast) server.stop()
    }

    /** Cambia las URI locales por direcciones http://… que el Chromecast sí puede leer. */
    private fun toCastItems(items: List<MediaItem>): List<MediaItem> {
        val base = server.baseUrl() ?: return items
        return items.map { item ->
            val id = item.mediaId
            val uri: Uri? = item.localConfiguration?.uri ?: local[id]?.localConfiguration?.uri
            if (uri == null || uri.scheme == "http") {
                item
            } else {
                server.register(id, uri)
                MediaItem.Builder()
                    .setMediaId(id)
                    .setUri("$base/audio/$id")
                    .setMimeType(server.mimeFor(uri))
                    .setMediaMetadata(
                        item.mediaMetadata.buildUpon()
                            .setArtworkUri(Uri.parse("$base/art/$id"))
                            .build()
                    )
                    .build()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        cast?.setSessionAvailabilityListener(null)
        session?.run {
            player.release()
            release()
        }
        exo.release()
        cast?.release()
        server.stop()
        session = null
        super.onDestroy()
    }
}
