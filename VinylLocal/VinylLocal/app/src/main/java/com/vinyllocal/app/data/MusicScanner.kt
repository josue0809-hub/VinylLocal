package com.vinyllocal.app.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lee TODA la música del dispositivo (almacenamiento interno + tarjeta SD / USB)
 * a través de MediaStore. VOLUME_EXTERNAL incluye todos los volúmenes montados.
 */
object MusicScanner {

    private const val MIN_DURATION_MS = 30_000L // descarta tonos y notas de voz cortas

    suspend fun scan(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION,
        )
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
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                songs += Song(
                    id = id,
                    title = c.getString(iTitle) ?: "Sin título",
                    artist = c.getString(iArtist).cleanArtist(),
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

    private fun String?.cleanArtist(): String =
        if (this.isNullOrBlank() || this == "<unknown>") "Desconocido" else this
}
