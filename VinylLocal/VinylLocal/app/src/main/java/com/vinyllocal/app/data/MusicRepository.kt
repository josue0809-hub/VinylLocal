package com.vinyllocal.app.data

import android.content.Context

object MusicRepository {

    /** MediaStore + carpetas extra, sin duplicar lo que MediaStore ya vio. */
    suspend fun scanAll(
        context: Context,
        extraFolders: Set<String>,
        known: Map<String, Song> = emptyMap(),
    ): List<Song> {
        val fromStore = MusicScanner.scan(context)
        if (extraFolders.isEmpty()) return fromStore
        val seen = fromStore.map { key(it) }.toHashSet()
        val fromFolders = SafScanner.scan(context, extraFolders, known).filter { key(it) !in seen }
        return fromStore + fromFolders
    }

    private fun key(s: Song) =
        "${s.artist.lowercase()}|${s.album.lowercase()}|${s.title.lowercase()}|${s.durationMs / 1000}"

    /** Agrupa por álbum. sort = "artist" o "album". Pistas por número. */
    fun group(songs: List<Song>, sort: String = "artist"): List<Album> {
        val albums = songs.groupBy { it.albumId }.map { (albumId, list) ->
            val sorted = list.sortedWith(compareBy({ it.track }, { it.title }))
            Album(albumId, sorted.first().album, sorted.first().artist, sorted)
        }
        return if (sort == "album") {
            albums.sortedWith(compareBy({ it.title.lowercase() }, { it.artist.lowercase() }))
        } else {
            albums.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
        }
    }
}
