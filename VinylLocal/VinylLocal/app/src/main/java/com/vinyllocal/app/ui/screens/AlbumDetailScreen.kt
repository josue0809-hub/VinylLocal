package com.vinyllocal.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.data.CoverStore
import com.vinyllocal.app.ui.components.RoundButton
import com.vinyllocal.app.ui.components.albumColor
import com.vinyllocal.app.ui.components.invalidateArt
import com.vinyllocal.app.ui.components.rememberAlbumArt
import com.vinyllocal.app.ui.theme.LcdGreen

private val Gray = Color(0xFF8A8A8A)

/**
 * Detalle del álbum: tapa grande (tócala para ampliarla con zoom), título, artista,
 * acciones (favorito, mezclar, "gira esto", cambiar portada) y la lista de pistas con su duración.
 */
@Composable
fun AlbumDetailScreen(
    vm: MainViewModel,
    album: Album,
    onBack: () -> Unit,
    onOpenTurntable: () -> Unit,
) {
    val ps by vm.player.state.collectAsState()
    val playingThis = vm.selectedAlbum?.id == album.id
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp > cfg.screenHeightDp * 1.25f
    var viewer by remember { mutableStateOf(false) }
    BackHandler(enabled = viewer) { viewer = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050505))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (wide) {
            // TV / horizontal: tapa y acciones a la izquierda, pistas a la derecha
            Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(
                    Modifier.weight(0.42f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Header(
                        vm, album, coverSize = minOf((cfg.screenHeightDp * 0.5f).dp, 320.dp),
                        onOpenViewer = { viewer = true }, onOpenTurntable = onOpenTurntable,
                    )
                }
                LazyColumn(Modifier.weight(0.58f).fillMaxHeight()) {
                    itemsIndexed(album.songs) { i, _ ->
                        TrackRow(vm, album, i, playingThis && ps.index == i, onOpenTurntable)
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(top = 56.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
            ) {
                item {
                    // un solo bloque (si no, los elementos de un item se superponen)
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Header(
                            vm, album, coverSize = (cfg.screenWidthDp * 0.62f).dp,
                            onOpenViewer = { viewer = true }, onOpenTurntable = onOpenTurntable,
                        )
                        Spacer(Modifier.height(20.dp))
                        Text(
                            "PISTAS", color = Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp, modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
                itemsIndexed(album.songs) { i, _ ->
                    TrackRow(vm, album, i, playingThis && ps.index == i, onOpenTurntable)
                }
            }
        }

        RoundButton(
            "✕",
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            size = 40.dp,
            onClick = onBack,
        )

        if (viewer) CoverViewer(album) { viewer = false }
    }
}

@Composable
private fun Header(
    vm: MainViewModel,
    album: Album,
    coverSize: Dp,
    onOpenViewer: () -> Unit,
    onOpenTurntable: () -> Unit,
) {
    val ctx = LocalContext.current
    val art = rememberAlbumArt(album.coverSong, 768)
    val fav = album.id.toString() in vm.favorites
    val hasCustom = CoverStore.version >= 0 && CoverStore.has(ctx, album.id)

    // elegir una portada de la galería (no requiere permisos)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && CoverStore.save(ctx, album.id, uri)) invalidateArt(album.id)
    }

    Box(
        Modifier
            .size(coverSize)
            .shadow(18.dp, RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(albumColor(album.id))
            .clickable(onClick = onOpenViewer)
    ) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    Spacer(Modifier.height(18.dp))
    Text(
        album.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        album.artist, color = Gray, fontSize = 14.sp, textAlign = TextAlign.Center,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionButton(
            if (fav) "✓" else "+", if (fav) "EN FAVORITOS" else "FAVORITO",
            active = fav, modifier = Modifier.weight(1f),
        ) { vm.toggleFavorite(album) }
        ActionButton("⇄", "MEZCLAR", modifier = Modifier.weight(1f)) {
            vm.playAlbumShuffled(album); onOpenTurntable()
        }
        ActionButton("◉", "GIRA ESTO", modifier = Modifier.weight(1f)) {
            vm.playAlbum(album); onOpenTurntable()
        }
        ActionButton("▣", "PORTADA", active = hasCustom, modifier = Modifier.weight(1f)) {
            picker.launch("image/*")
        }
    }
    if (hasCustom) {
        Spacer(Modifier.height(10.dp))
        Text(
            "Restaurar portada original",
            color = Gray, fontSize = 12.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable {
                CoverStore.remove(ctx, album.id)
                invalidateArt(album.id)
            },
        )
    }
}

@Composable
private fun ActionButton(
    icon: String,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color(0xFF111111))
            .border(1.dp, if (active) LcdGreen else Color(0xFF2A2A2A), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, color = if (active) LcdGreen else Color.White, fontSize = 20.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = if (active) LcdGreen else Color(0xFFCCCCCC), fontSize = 9.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TrackRow(
    vm: MainViewModel,
    album: Album,
    index: Int,
    current: Boolean,
    onOpenTurntable: () -> Unit,
) {
    val song = album.songs[index]
    val color = if (current) LcdGreen else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { vm.playAlbum(album, index); onOpenTurntable() }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${index + 1}", color = if (current) LcdGreen else Gray, fontSize = 12.sp, modifier = Modifier.width(28.dp))
        Text(
            song.title, color = color, fontSize = 14.sp,
            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(formatDuration(song.durationMs), color = Gray, fontSize = 12.sp)
    }
}

/** Visor de la portada a pantalla completa: pellizca para ampliar, arrastra para mover, doble toque para alternar. */
@Composable
private fun CoverViewer(album: Album, onClose: () -> Unit) {
    val art = rememberAlbumArt(album.coverSong, 1024)
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (art != null) {
            Image(
                art, null,
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale <= 1.01f) Offset.Zero else offset + pan
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit,
            )
        }
        RoundButton(
            "✕",
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            size = 40.dp,
            onClick = onClose,
        )
        Text(
            "pellizca para ampliar  ·  doble toque",
            color = Gray, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}
