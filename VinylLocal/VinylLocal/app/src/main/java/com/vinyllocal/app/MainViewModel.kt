package com.vinyllocal.app

import android.app.Application
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.data.MusicRepository
import com.vinyllocal.app.data.SettingsStore
import com.vinyllocal.app.data.Song
import com.vinyllocal.app.data.db.AppDatabase
import com.vinyllocal.app.data.db.toEntity
import com.vinyllocal.app.data.db.toSong
import com.vinyllocal.app.player.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val player = PlayerController(app)
    private val dao = AppDatabase.get(app).songDao()
    private val settings = SettingsStore(app)

    var albums by mutableStateOf<List<Album>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set
    var selectedAlbum by mutableStateOf<Album?>(null)
        private set
    var folders by mutableStateOf(settings.folders().toList())
        private set
    var sortMode by mutableStateOf(settings.sort())
        private set
    var favorites by mutableStateOf(settings.favorites())
        private set
    var showDoor by mutableStateOf(settings.showDoor())
        private set
    var detailAlbum by mutableStateOf<Album?>(null)
        private set

    val songCount: Int get() = allSongs.size

    private var allSongs: List<Song> = emptyList()
    private var started = false
    private var scanJob: Job? = null
    private var observerJob: Job? = null

    // Si agregas o borras música en el teléfono, la biblioteca se actualiza sola.
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (!started) return
            observerJob?.cancel()
            observerJob = viewModelScope.launch {
                delay(2_000)
                rescan()
            }
        }
    }

    init {
        player.connect()
        app.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer
        )
    }

    private fun regroup() {
        albums = MusicRepository.group(allSongs, sortMode)
    }

    /** Muestra primero la caché (instantáneo) y luego reescanea en segundo plano. */
    fun load() {
        if (started) return
        started = true
        viewModelScope.launch {
            loading = true
            val cached = dao.all()
            if (cached.isNotEmpty()) {
                allSongs = cached.map { it.toSong() }
                regroup()
                loading = false
            }
            rescan()
        }
    }

    /** Reescaneo incremental: solo se escriben en la base las diferencias. */
    fun rescan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            scanning = true
            val old = dao.all()
            val known = old.filter { it.id < 0 }.associate { it.uri to it.toSong() }
            val songs = MusicRepository.scanAll(getApplication(), settings.folders(), known)

            val oldById = old.associateBy { it.id }
            val entities = songs.map { it.toEntity() }
            val upserts = entities.filter { oldById[it.id] != it }
            val removed = oldById.keys - entities.map { it.id }.toSet()
            if (upserts.isNotEmpty() || removed.isNotEmpty()) {
                dao.applyDiff(upserts, removed.toList())
            }

            allSongs = songs
            regroup()
            loading = false
            scanning = false
        }
    }

    fun setSort(mode: String) {
        settings.setSort(mode)
        sortMode = mode
        regroup()
    }

    fun addFolder(uri: Uri) {
        getApplication<Application>().contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        settings.add(uri.toString())
        folders = settings.folders().toList()
        rescan()
    }

    fun removeFolder(uri: String) {
        runCatching {
            getApplication<Application>().contentResolver.releasePersistableUriPermission(
                Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        settings.remove(uri)
        folders = settings.folders().toList()
        rescan()
    }

    fun openDetail(album: Album) { detailAlbum = album }

    fun updateShowDoor(on: Boolean) {
        settings.setShowDoor(on)
        showDoor = on
    }

    fun toggleFavorite(album: Album) {
        val id = album.id.toString()
        settings.setFavorite(id, id !in favorites)
        favorites = settings.favorites()
    }

    /** Reproduce el álbum con sus pistas en orden aleatorio. */
    fun playAlbumShuffled(album: Album) {
        playAlbum(album.copy(songs = album.songs.shuffled()))
    }

    fun playAlbum(album: Album, index: Int = 0) {
        selectedAlbum = album
        player.play(album.songs, index)
    }

    /** Pasa al álbum siguiente (+1) o anterior (-1) de la colección y lo reproduce. */
    fun playRelativeAlbum(delta: Int) {
        val list = albums
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.id == selectedAlbum?.id }
        val next = if (cur < 0) 0 else (cur + delta).mod(list.size)
        playAlbum(list[next])
    }

    /** Toda la colección en orden aleatorio, como un "álbum" virtual. */
    fun playAllShuffled() {
        val all = allSongs.shuffled()
        if (all.isEmpty()) return
        val mix = Album(ALL_MIX_ID, "Toda mi música", "Mezcla aleatoria", all)
        selectedAlbum = mix
        player.play(all, 0)
    }

    /** Cambia de pista dentro del álbum actual (al deslizar discos en el tocadiscos). */
    fun selectTrack(index: Int) = player.seekToIndex(index)

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
        player.release()
    }

    private companion object {
        const val ALL_MIX_ID = Long.MIN_VALUE + 1
    }
}
