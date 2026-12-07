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

    val songCount: Int get() = albums.sumOf { it.songs.size }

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

    /** Muestra primero la caché (instantáneo) y luego reescanea en segundo plano. */
    fun load() {
        if (started) return
        started = true
        viewModelScope.launch {
            loading = true
            val cached = dao.all()
            if (cached.isNotEmpty()) {
                albums = MusicRepository.group(cached.map { it.toSong() })
                loading = false
            }
            rescan()
        }
    }

    fun rescan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            scanning = true
            val songs = MusicRepository.scanAll(getApplication(), settings.folders())
            dao.replaceAll(songs.map { it.toEntity() })
            albums = MusicRepository.group(songs)
            loading = false
            scanning = false
        }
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

    fun playAlbum(album: Album, index: Int = 0) {
        selectedAlbum = album
        player.play(album.songs, index)
    }

    /** Cambia de pista dentro del álbum actual (al deslizar discos en el tocadiscos). */
    fun selectTrack(index: Int) = player.seekToIndex(index)

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
        player.release()
    }
}
