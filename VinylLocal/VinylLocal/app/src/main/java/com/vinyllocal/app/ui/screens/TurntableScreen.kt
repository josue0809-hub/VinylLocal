package com.vinyllocal.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged

/** Pantalla 2: tocadiscos (arriba) + mesa de madera con los discos de la pista (abajo). */
@Composable
fun TurntableScreen(vm: MainViewModel, onBack: () -> Unit) {
    val album = vm.selectedAlbum ?: return
    val ps by vm.player.state.collectAsState()
    val index = ps.index.coerceIn(0, album.songs.lastIndex)
    val song = album.songs[index]
    val art = rememberAlbumArt(song)

    // Giro continuo del vinilo mientras suena
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(ps.isPlaying) {
        if (ps.isPlaying) {
            while (true) {
                rotation.snapTo(rotation.value % 360f)
                rotation.animateTo(
                    rotation.value + 360f,
                    animationSpec = tween(2400, easing = LinearEasing),
                )
            }
        }
    }

    // Aguja: reposo -> sobre el disco -> avanza hacia el centro con el progreso
    val armTarget = when {
        !ps.hasQueue -> 0f
        else -> 16f + 18f * ps.progress
    }
    val armAngle by animateFloatAsState(armTarget, tween(600), label = "arm")

    Column(Modifier.fillMaxSize()) {
        // ---------- Parte superior: tocadiscos ----------
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1.25f)
                .background(MetalBrush)
        ) {
            Vinyl(
                size = 400.dp,
                color = albumColor(album.id).copy(alpha = 1f).let { VinylBlack.mix(it) },
                art = art,
                rotation = rotation.value,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (-150).dp),
            )
            Tonearm(
                angleDeg = armAngle,
                modifier = Modifier.align(Alignment.TopEnd).size(width = 190.dp, height = 330.dp),
            )

            // Botón volver
            Box(
                Modifier
                    .statusBarsPadding()
                    .padding(12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(onClick = onBack)
                    .align(Alignment.TopStart),
                contentAlignment = Alignment.Center,
            ) { Text("‹", color = Color.White, fontSize = 26.sp) }

            // Panel de control + LCD
            Column(
                Modifier.align(Alignment.BottomEnd).padding(16.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeckButton("⇄", ledOn = ps.shuffle, ledColor = LedGreen) {
                        vm.player.toggleShuffle()
                    }
                    DeckButton("❚❚", ledOn = !ps.isPlaying && ps.hasQueue, ledColor = LedRed) {
                        vm.player.pause()
                    }
                    DeckButton("▶", ledOn = ps.isPlaying, ledColor = LedGreen) {
                        vm.player.resume()
                    }
                    DeckButton("⏭", ledOn = false, ledColor = LedGreen) {
                        vm.player.next()
                    }
                }
                Spacer(Modifier.height(8.dp))
                LcdDisplay(
                    text = "${index + 1}. ${song.title}",
                    modifier = Modifier.width(248.dp),
                )
            }
        }

        // ---------- Parte inferior: mesa de madera con discos ----------
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(WoodBrush)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            val screenW = LocalConfiguration.current.screenWidthDp.dp
            val pageSize = 240.dp
            val pager = rememberPagerState(initialPage = index) { album.songs.size }

            // El deslizamiento del usuario cambia la canción...
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
                    if (page != vm.player.state.value.index) vm.selectTrack(page)
                }
            }
            // ...y los cambios de canción (siguiente automática) mueven el pager.
            LaunchedEffect(ps.index) {
                if (pager.currentPage != ps.index && ps.index in album.songs.indices) {
                    pager.animateScrollToPage(ps.index)
                }
            }

            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(pageSize),
                contentPadding = PaddingValues(horizontal = (screenW - pageSize) / 2),
            ) { page ->
                val s = album.songs[page]
                val pageArt = rememberAlbumArt(s)
                Vinyl(
                    size = pageSize - 12.dp,
                    color = VinylBlack.mix(albumColor(album.id)),
                    art = pageArt,
                    modifier = Modifier.padding(6.dp),
                )
            }
        }
    }
}

/** Mezcla ligera de dos colores para dar un tinte al vinilo. */
private fun Color.mix(other: Color, t: Float = 0.35f): Color = Color(
    red = red + (other.red - red) * t,
    green = green + (other.green - green) * t,
    blue = blue + (other.blue - blue) * t,
)
