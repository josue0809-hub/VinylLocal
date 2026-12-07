package com.vinyllocal.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Escanea carpetas que el usuario eligió con el selector del sistema
 * (útil para SD/USB u otras rutas que MediaStore no indexe).
 */
object SafScanner {

    suspend fun scan(
        context: Context,
        trees: Set<String>,
        known: Map<String, Song> = emptyMap(),
    ): List<Song> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<Song>()
            val retriever = MediaMetadataRetriever()
            try {
                trees.forEach { t ->
                    DocumentFile.fromTreeUri(context, Uri.parse(t))?.let {
                        walk(context, it, retriever, out, known)
                    }
                }
            } finally {
                retriever.release()
            }
            out
        }

    private fun walk(
        ctx: Context, dir: DocumentFile, r: MediaMetadataRetriever,
        out: MutableList<Song>, known: Map<String, Song>,
    ) {
        for (f in dir.listFiles()) {
            if (f.isDirectory) {
                walk(ctx, f, r, out, known)
            } else if (f.type?.startsWith("audio/") == true) {
                val cached = known[f.uri.toString()]
                if (cached != null) out += cached          // ya leído antes: no se relee
                else readSong(ctx, f, r, dir.name)?.let { out += it }
            }
        }
    }

    private fun readSong(ctx: Context, f: DocumentFile, r: MediaMetadataRetriever, parent: String?): Song? {
        return try {
            r.setDataSource(ctx, f.uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (dur < 30_000L) return null
            val title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: (f.name ?: "Sin título").substringBeforeLast('.')
            val artist = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST))
                ?.takeIf { it.isNotBlank() } ?: "Desconocido"
            val album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() } ?: (parent ?: "Álbum desconocido")
            val track = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.toIntOrNull() ?: 0
            Song(
                id = negHash(f.uri.toString()),
                title = title,
                artist = artist,
                album = album,
                albumId = negHash("$artist|$album"),
                track = track,
                durationMs = dur,
                uriString = f.uri.toString(),
            )
        } catch (e: Exception) {
            null
        }
    }

    /** IDs negativos para no chocar con los de MediaStore (siempre positivos). */
    private fun negHash(s: String): Long = -abs(s.hashCode().toLong()) - 1
}
