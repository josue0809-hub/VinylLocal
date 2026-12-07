package com.vinyllocal.app.data

import android.content.Context

object MusicRepository {

    /** MediaStore + carpetas extra, sin duplicar lo que MediaStore ya vio. */
    suspend fun scanAll(context: Context, extraFolders: Set<String>): List<Song> {
        val fromStore = MusicScanner.scan(context)
        if (extraFolders.isEmpty()) return fromStore
        val known = fromStore.map { key(it) }.toHashSet()
        val fromFolders = SafScanner.scan(context, extraFolders).filter { key(it) !in known }
        return fromStore + fromFolders
    }

    private fun key(s: Song) =
        "${s.artist.lowercase()}|${s.album.lowercase()}|${s.title.lowercase()}|${s.durationMs / 1000}"

    /** Agrupa por álbum. Ordena por artista, álbum y número de pista. */
    fun group(songs: List<Song>): List<Album> =
        songs.groupBy { it.albumId }
            .map { (albumId, list) ->
                val sorted = list.sortedWith(compareBy({ it.track }, { it.title }))
                Album(albumId, sorted.first().album, sorted.first().artist, sorted)
            }
            .sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
}
