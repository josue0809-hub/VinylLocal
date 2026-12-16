package com.vinyllocal.app.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lee TODA la música del dispositivo (almacenamiento interno + tarjeta SD / USB)
 * a través de MediaStore. VOLUME_EXTERNAL incluye todos los volúmenes montados.
 */
object MusicScanner {

    private const val MIN_DURATION_MS = 30_000L // descarta tonos y notas de voz cortas
    private const val ALBUM_ARTIST_COL = "album_artist" // MediaStore.Audio.Media.ALBUM_ARTIST (API 30)

    suspend fun scan(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DURATION)
            if (Build.VERSION.SDK_INT >= 30) add(ALBUM_ARTIST_COL)
        }.toTypedArray()
        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf(MIN_DURATION_MS.toString())

        val songs = mutableListOf<Song>()
        context.contentResolver.query(collection, projection, selection, args, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iAlbumArtist = c.getColumnIndex(ALBUM_ARTIST_COL)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                songs += Song(
                    id = id,
                    title = c.getString(iTitle) ?: "Sin título",
                    artist = pickArtist(
                        c.getString(iArtist),
                        if (iAlbumArtist >= 0) c.getString(iAlbumArtist) else null,
                    ),
                    album = c.getString(iAlbum) ?: "Álbum desconocido",
                    albumId = c.getLong(iAlbumId),
                    track = c.getInt(iTrack) % 1000, // 1002 = disco 1, pista 2
                    durationMs = c.getLong(iDur),
                    uriString = ContentUris.withAppendedId(collection, id).toString(),
                )
            }
        }
        songs
    }

    private fun String?.isReal() = !this.isNullOrBlank() && this != "<unknown>"

    /** Artista de la pista; si falta, el artista del álbum; si no, "Desconocido". */
    private fun pickArtist(artist: String?, albumArtist: String?): String = when {
        artist.isReal() -> artist!!
        albumArtist.isReal() -> albumArtist!!
        else -> "Desconocido"
    }
}
