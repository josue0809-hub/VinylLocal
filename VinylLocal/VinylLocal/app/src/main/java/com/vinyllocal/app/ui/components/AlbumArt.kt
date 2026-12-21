package com.vinyllocal.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.vinyllocal.app.data.CoverStore
import com.vinyllocal.app.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val artCache = LruCache<Long, ImageBitmap>(64)

private fun loadArt(ctx: Context, s: Song, size: Int): ImageBitmap? {
    // 1) portada elegida por el usuario
    CoverStore.load(ctx, s.albumId, maxOf(size, 768))?.let { return it.asImageBitmap() }
    // Canciones de MediaStore: miniatura del sistema. Carpetas externas: portada embebida.
    if (Build.VERSION.SDK_INT >= 29 && s.uri.authority == "media") {
        runCatching {
            return ctx.contentResolver.loadThumbnail(s.uri, Size(size, size), null).asImageBitmap()
        }
    }
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(ctx, s.uri)
        r.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    } catch (e: Exception) {
        null
    } finally {
        r.release()
    }
}

/** Carga la portada de una canción local (con caché por álbum). */
@Composable
fun rememberAlbumArt(song: Song?, size: Int = 512): ImageBitmap? {
    val ctx = LocalContext.current
    val art by produceState<ImageBitmap?>(initialValue = null, key1 = song?.albumId, key2 = CoverStore.version) {
        value = song?.let { s ->
            artCache.get(s.albumId) ?: withContext(Dispatchers.IO) { loadArt(ctx, s, size) }
                ?.also { artCache.put(s.albumId, it) }
        }
    }
    return art
}

/** Olvida la portada en memoria de un álbum (tras cambiarla o restaurarla). */
fun invalidateArt(albumId: Long) { artCache.remove(albumId) }

/** Color estable por álbum, para vinilos/portadas sin imagen. */
fun albumColor(albumId: Long): Color =
    Color.hsv((((albumId % 360) + 360) % 360).toFloat(), 0.45f, 0.38f)
