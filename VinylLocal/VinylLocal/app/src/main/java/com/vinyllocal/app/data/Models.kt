package com.vinyllocal.app.data

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val track: Int,
    val durationMs: Long,
    val uriString: String,
) {
    val uri: Uri get() = Uri.parse(uriString)
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val songs: List<Song>,
) {
    val coverSong: Song get() = songs.first()
}
