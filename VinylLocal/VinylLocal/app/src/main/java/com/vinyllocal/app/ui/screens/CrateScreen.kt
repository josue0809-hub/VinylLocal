package com.vinyllocal.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*

/** Pantalla 1: la "caja de discos" con las portadas inclinadas en 3D. */
@Composable
fun CrateScreen(vm: MainViewModel, onOpenTurntable: () -> Unit, onOpenSettings: () -> Unit) {
    val ps by vm.player.state.collectAsState()
    val selected = vm.selectedAlbum
    val nowPlaying = selected?.songs?.getOrNull(ps.index)

    Box(
        Modifier
            .fillMaxSize()
            .background(WoodBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            // Barra superior: LCD + play/pausa
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton("⚙", onClick = onOpenSettings)
                Spacer(Modifier.width(8.dp))
                LcdDisplay(
                    text = nowPlaying?.title ?: "Elige un disco",
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                RoundButton(
                    label = if (ps.isPlaying) "❚❚" else "▶",
                    enabled = ps.hasQueue,
                ) { vm.player.toggle() }
            }

            // Pila de discos
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 20.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                itemsIndexed(vm.albums, key = { _, a -> a.id }) { i, album ->
                    AlbumSpine(
                        album = album,
                        index = i,
                        selected = album.id == selected?.id,
                    ) { vm.playAlbum(album) }
                }
            }

            // Portada grande del disco seleccionado
            if (selected != null) {
                FeaturedCover(selected)
            }
        }

        RoundButton(
            label = "◉",
            enabled = selected != null,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            onClick = onOpenTurntable,
        )
    }
}

@Composable
private fun AlbumSpine(album: Album, index: Int, selected: Boolean, onClick: () -> Unit) {
    val art = rememberAlbumArt(album.coverSong, size = 256)
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(vertical = 2.dp)
            .graphicsLayer {
                rotationX = 38f                       // inclinación tipo caja de discos
                cameraDistance = 14f * density
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(RoundedCornerShape(3.dp))
            .border(
                if (selected) 2.dp else 0.dp,
                if (selected) LcdGreen else Color.Transparent,
                RoundedCornerShape(3.dp),
            )
            .clickable(onClick = onClick)
    ) {
        if (art != null) {
            Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(albumColor(album.id)))
        }
        // Pestaña con el artista, alternando izquierda/derecha
        Text(
            album.artist.uppercase(),
            color = Color(0xFFE8E0D0),
            fontSize = 10.sp,
            maxLines = 1,
            modifier = Modifier
                .align(if (index % 2 == 0) Alignment.TopStart else Alignment.TopEnd)
                .padding(horizontal = 6.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xCC1B1B1B))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun FeaturedCover(album: Album) {
    val art = rememberAlbumArt(album.coverSong)
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(180.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(albumColor(album.id))
        ) {
            if (art != null) {
                Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(album.title, color = Color.White, fontSize = 15.sp, maxLines = 1)
        Text(album.artist, color = Color(0xFFBBAA99), fontSize = 12.sp, maxLines = 1)
    }
}
