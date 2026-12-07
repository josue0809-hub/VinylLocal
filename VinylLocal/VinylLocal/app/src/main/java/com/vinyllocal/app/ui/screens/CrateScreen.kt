package com.vinyllocal.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Pantalla 1: caja de discos en 3D.
 * Desliza hacia arriba/abajo: la portada del frente se voltea sobre la pila
 * (las ya vistas quedan como tiras con su pestaña de artista) y aparece la siguiente.
 */
@Composable
fun CrateScreen(vm: MainViewModel, onOpenTurntable: () -> Unit, onOpenSettings: () -> Unit) {
    val ps by vm.player.state.collectAsState()
    val selected = vm.selectedAlbum
    val nowPlaying = selected?.songs?.getOrNull(ps.index)
    val albums = vm.albums
    val scope = rememberCoroutineScope()

    // Posición continua en la pila: 0f = primer álbum, 1f = segundo, ...
    val pos = remember { Animatable(0f) }
    LaunchedEffect(albums.size) {
        if (albums.isNotEmpty() && pos.value > albums.lastIndex) {
            pos.snapTo(albums.lastIndex.toFloat())
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(WoodBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            // Barra superior: ajustes, mezcla total, LCD, play/pausa
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton("⚙", onClick = onOpenSettings)
                Spacer(Modifier.width(8.dp))
                RoundButton("⇄", enabled = albums.isNotEmpty()) { vm.playAllShuffled() }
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

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(albums.size) {
                        val stepPx = 90.dp.toPx()
                        val maxPos = (albums.size - 1).coerceAtLeast(0).toFloat()
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    pos.animateTo(pos.value.roundToInt().toFloat(), spring())
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    pos.animateTo(pos.value.roundToInt().toFloat(), spring())
                                }
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                // arrastrar hacia arriba = siguiente disco
                                pos.snapTo((pos.value - dragAmount / stepPx).coerceIn(0f, maxPos))
                            }
                        }
                    }
            ) {
                val hDp = maxHeight
                val wDp = maxWidth
                val card = minOf(wDp - 40.dp, hDp * 0.46f)
                val captionH = 64.dp
                val yFront = hDp - captionH               // borde inferior de la portada frontal
                val pileBottom = yFront - card * 0.92f    // borde inferior de la 1.ª tira de la pila
                val step = 24.dp
                val maxStrips = ((pileBottom - 64.dp) / step).toInt().coerceIn(3, 14)
                val stripH = card * 0.2f
                val x0 = (wDp - card) / 2

                if (albums.isNotEmpty()) {
                    val p = pos.value
                    val lo = (floor(p).toInt() - maxStrips - 1).coerceAtLeast(0)
                    val hi = (ceil(p).toInt() + 1).coerceAtMost(albums.lastIndex)

                    for (i in lo..hi) {
                        val d = i - p
                        if (d >= 1f) continue            // aún escondida detrás de la frontal
                        val album = albums[i]

                        val yBottom: Dp
                        val tilt: Float
                        val z: Float
                        when {
                            d >= 0f -> {                 // detrás de la frontal, lista para aparecer
                                yBottom = yFront; tilt = 6f; z = 9f - d
                            }
                            d > -1f -> {                 // volteándose hacia la pila
                                val t = -d
                                yBottom = lerp(yFront, pileBottom, t)
                                tilt = 6f + 72f * t
                                z = 10f
                            }
                            else -> {                    // ya en la pila, como tira
                                val k = -d
                                yBottom = pileBottom - step * (k - 1f)
                                tilt = 78f
                                z = -k
                            }
                        }
                        val alpha = if (d <= -1f) (maxStrips + 0.5f + d).coerceIn(0f, 1f) else 1f

                        key(album.id) {
                            CrateCard(
                                album = album,
                                size = card,
                                modifier = Modifier.offset(x = x0, y = yBottom - card),
                                tilt = tilt,
                                alpha = alpha,
                                z = z,
                                highlighted = album.id == selected?.id,
                            ) {
                                if (i == pos.value.roundToInt()) vm.playAlbum(album)
                                else scope.launch { pos.animateTo(i.toFloat(), spring()) }
                            }

                            // Pestaña con el artista sobre el borde visible de la tira
                            if (d <= -1f && -d <= 10f) {
                                Box(
                                    Modifier
                                        .offset(x = x0, y = yBottom - stripH + 2.dp)
                                        .width(card)
                                        .zIndex(z + 0.5f)
                                        .graphicsLayer { this.alpha = alpha },
                                    contentAlignment =
                                        if (i % 2 == 0) Alignment.CenterStart else Alignment.CenterEnd,
                                ) {
                                    Text(
                                        album.artist.uppercase(),
                                        color = Color(0xFFE8E0D0),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color(0xCC1B1B1B))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Título del álbum frontal
                    val front = albums[p.roundToInt().coerceIn(0, albums.lastIndex)]
                    Column(
                        Modifier
                            .offset(y = yFront + 6.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            front.title, color = Color.White, fontSize = 15.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "${front.artist} · ${p.roundToInt() + 1}/${albums.size}",
                            color = Color(0xFFBBAA99), fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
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
private fun CrateCard(
    album: Album,
    size: Dp,
    modifier: Modifier,
    tilt: Float,
    alpha: Float,
    z: Float,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val art = rememberAlbumArt(album.coverSong, 384)
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .zIndex(z)
            .size(size)
            .graphicsLayer {
                rotationX = tilt
                cameraDistance = 22f * density
                transformOrigin = TransformOrigin(0.5f, 1f) // gira sobre su borde inferior
                this.alpha = alpha
            }
            .clip(shape)
            .border(
                if (highlighted) 2.dp else 0.dp,
                if (highlighted) LcdGreen else Color.Transparent,
                shape,
            )
            .clickable(onClick = onClick)
    ) {
        if (art != null) {
            Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(albumColor(album.id)), Alignment.Center) {
                Text(
                    album.title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                    textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}
