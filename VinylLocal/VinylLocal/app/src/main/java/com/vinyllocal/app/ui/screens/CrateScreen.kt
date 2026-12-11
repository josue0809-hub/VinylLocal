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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.R
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val Cream = Color(0xFFE8E0D0)

/**
 * Pantalla 1: caja de discos en 3D.
 * Desliza arriba/abajo: la portada del frente se voltea hacia la pila (las ya vistas
 * quedan como tiras con su pestaña de artista) y aparece la siguiente.
 */
@Composable
fun CrateScreen(vm: MainViewModel, onOpenTurntable: () -> Unit, onOpenSettings: () -> Unit) {
    val ps by vm.player.state.collectAsState()
    val selected = vm.selectedAlbum
    val nowPlaying = selected?.songs?.getOrNull(ps.index)
    val albums = vm.albums
    val scope = rememberCoroutineScope()
    val woodDark = rememberTexture(R.drawable.tex_wood_dark)
    val woodTable = rememberTexture(R.drawable.tex_wood_table)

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
            .background(woodDark)
    ) {
        // viñeta oscura arriba y abajo
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xAA000000), Color.Transparent, Color.Transparent, Color(0xAA000000))
                    )
                )
        )

        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                // Barra superior: ajustes, LCD, play/pausa
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton("⚙", size = 52.dp, onClick = onOpenSettings)
                    Spacer(Modifier.width(10.dp))
                    LcdDisplay(
                        text = nowPlaying?.title ?: "Elige un disco",
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    RoundButton(
                        label = if (ps.isPlaying) "❚❚" else "▶",
                        enabled = ps.hasQueue,
                        tint = LcdGreen,
                        size = 52.dp,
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
                    val wDp = maxWidth
                    val hDp = maxHeight

                    val side = wDp * 0.80f                      // lado de la portada frontal
                    val yFront = hDp - 150.dp                   // borde inferior de la portada frontal
                    val frontTop = yFront - side * 0.97f
                    val stripH = 38.dp
                    val step = 30.dp
                    val pileBottom = frontTop + 10.dp           // borde inferior de la 1.ª tira
                    val maxStrips = ((pileBottom - stripH) / step + 1f).toInt().coerceIn(3, 16)

                    Box(Modifier.fillMaxSize()) {

                        // ---- Cajón de madera (fondo): paredes en perspectiva ----
                        Canvas(Modifier.fillMaxSize().zIndex(-100f)) {
                            val w = size.width
                            val h = size.height
                            val top = (frontTop - 14.dp).toPx()
                            val bot = h - 6.dp.toPx()
                            val outer = Path().apply {
                                moveTo(w * 0.07f, top); lineTo(w * 0.93f, top)
                                lineTo(w * 0.985f, bot); lineTo(w * 0.015f, bot); close()
                            }
                            drawPath(outer, woodTable)
                            drawPath(outer, Color(0x77000000))
                            val inner = Path().apply {
                                val t2 = top + 8.dp.toPx()
                                val b2 = (yFront + 90.dp).toPx()
                                moveTo(w * 0.14f, t2); lineTo(w * 0.86f, t2)
                                lineTo(w * 0.945f, b2); lineTo(w * 0.055f, b2); close()
                            }
                            drawPath(inner, Color(0xFF0D0805))
                            drawPath(outer, Color(0x33FFFFFF), style = Stroke(2.dp.toPx()))
                        }

                        // ---- Portadas y tiras ----
                        if (albums.isNotEmpty()) {
                            val p = pos.value
                            val lo = (floor(p).toInt() - maxStrips - 1).coerceAtLeast(0)
                            val hi = (ceil(p).toInt() + 1).coerceAtMost(albums.lastIndex)

                            for (i in lo..hi) {
                                val d = i - p
                                if (d >= 1f) continue            // aún escondida detrás de la frontal
                                val album = albums[i]

                                val w: Dp
                                val h: Dp
                                val yBottom: Dp
                                val tilt: Float
                                val z: Float
                                val stripness: Float
                                when {
                                    d >= 0f -> {                 // portada frontal / lista para aparecer
                                        w = side; h = side; yBottom = yFront
                                        tilt = 12f; z = 9f - d; stripness = 0f
                                    }
                                    d > -1f -> {                 // volteándose hacia la pila
                                        val t = -d
                                        w = side
                                        h = lerp(side, stripH, t)
                                        yBottom = lerp(yFront, pileBottom, t)
                                        tilt = 12f * (1f - t)
                                        z = 10f
                                        stripness = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
                                    }
                                    else -> {                    // ya en la pila, como tira
                                        val k = -d
                                        w = (side * (1f - 0.016f * (k - 1f))).coerceAtLeast(side * 0.8f)
                                        h = stripH
                                        yBottom = pileBottom - step * (k - 1f)
                                        tilt = 0f; z = -k; stripness = 1f
                                    }
                                }
                                val alpha = if (d <= -1f) (maxStrips + 0.5f + d).coerceIn(0f, 1f) else 1f

                                key(album.id) {
                                    CrateCard(
                                        album = album,
                                        index = i,
                                        width = w,
                                        height = h,
                                        modifier = Modifier.offset(x = (wDp - w) / 2, y = yBottom - h),
                                        tilt = tilt,
                                        alpha = alpha,
                                        z = z,
                                        stripness = stripness,
                                        highlighted = album.id == selected?.id,
                                    ) {
                                        if (i == pos.value.roundToInt()) vm.playAlbum(album)
                                        else scope.launch { pos.animateTo(i.toFloat(), spring()) }
                                    }
                                }
                            }
                        }

                        // ---- Tapa oscura abierta + cantos de otros discos (delante) ----
                        Canvas(Modifier.fillMaxSize().zIndex(11f)) {
                            val w = size.width
                            val cw = side.toPx()
                            val x0 = (w - cw) / 2
                            val yF = yFront.toPx()
                            val panelH = 56.dp.toPx()
                            val panel = Path().apply {
                                moveTo(x0, yF); lineTo(x0 + cw, yF)
                                lineTo(x0 + cw * 1.07f, yF + panelH); lineTo(x0 - cw * 0.07f, yF + panelH)
                                close()
                            }
                            drawPath(
                                panel,
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1B1B1B), Color(0xFF2C2C2C)),
                                    startY = yF, endY = yF + panelH,
                                )
                            )
                            val edgeColors = listOf(
                                Color(0xFF1A1A1A), Color(0xFF5A2330), Color(0xFF202020), Color(0xFF8A6A2A)
                            )
                            var y = yF + panelH
                            edgeColors.forEachIndexed { n, c ->
                                val grow = cw * (0.07f + 0.01f * (n + 1))
                                val eh = 8.dp.toPx()
                                val edge = Path().apply {
                                    moveTo(x0 - grow + eh * 0.2f, y); lineTo(x0 + cw + grow - eh * 0.2f, y)
                                    lineTo(x0 + cw + grow + eh * 0.2f, y + eh); lineTo(x0 - grow - eh * 0.2f, y + eh)
                                    close()
                                }
                                drawPath(edge, c)
                                y += eh
                            }
                        }

                        // ---- Etiquetas pegadas en las paredes del cajón ----
                        Text(
                            "USED - $5.00",
                            color = Color(0xFF3A3024),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .offset(x = wDp * 0.01f, y = yFront - 60.dp)
                                .zIndex(12f)
                                .rotate(-90f)
                                .background(Color(0xDDE6DCC6))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Text(
                            "VINYL LOCAL",
                            color = Color(0xFFE8E0D0),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .offset(x = wDp * 0.88f, y = yFront - 70.dp)
                                .zIndex(12f)
                                .rotate(90f)
                                .background(Color(0xCC8A2B2B))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )

                        // ---- Borde frontal del cajón con el título del álbum ----
                        if (albums.isNotEmpty()) {
                            val front = albums[pos.value.roundToInt().coerceIn(0, albums.lastIndex)]
                            Box(
                                Modifier
                                    .offset(x = wDp * 0.015f, y = yFront + 90.dp)
                                    .width(wDp * 0.97f)
                                    .height(60.dp)
                                    .zIndex(13f)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(woodTable),
                            ) {
                                Box(Modifier.fillMaxSize().background(Color(0x66000000)))
                                Column(
                                    Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 72.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        front.title, color = Cream, fontSize = 15.sp,
                                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        "${front.artist} · ${pos.value.roundToInt() + 1}/${albums.size}",
                                        color = Color(0xFFBBAA99), fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Botones de las esquinas: mezcla total y tocadiscos
            RoundButton(
                "⇄",
                enabled = albums.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                size = 54.dp,
            ) { vm.playAllShuffled() }
            RoundButton(
                "◉",
                enabled = selected != null,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                size = 54.dp,
                onClick = onOpenTurntable,
            )
        }
    }
}

/**
 * Portada del frente (stripness = 0) o tira de la pila (stripness = 1):
 * cuerpo oscuro, franja delgada de la portada y pestaña con el artista.
 */
@Composable
private fun CrateCard(
    album: Album,
    index: Int,
    width: Dp,
    height: Dp,
    modifier: Modifier,
    tilt: Float,
    alpha: Float,
    z: Float,
    stripness: Float,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val art = rememberAlbumArt(album.coverSong, 384)
    val shape = RoundedCornerShape(if (stripness > 0.5f) 2.dp else 4.dp)
    Box(
        modifier
            .zIndex(z)
            .width(width)
            .height(height)
            .graphicsLayer {
                rotationX = tilt
                cameraDistance = 18f * density
                transformOrigin = TransformOrigin(0.5f, 1f)   // gira sobre su borde inferior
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
        // Portada completa (se va tapando al convertirse en tira)
        if (art != null) {
            Image(
                art, null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            )
        } else {
            Box(Modifier.fillMaxSize().background(albumColor(album.id)), Alignment.Center) {
                if (stripness < 0.2f) {
                    Text(
                        album.title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                        textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        if (stripness > 0f) {
            // cuerpo oscuro del disco visto de canto
            Box(Modifier.fillMaxSize().alpha(stripness).background(Color(0xFF181614)))
            // franja delgada con colores de la portada
            val bandAlign = when (index % 3) {
                0 -> Alignment.TopCenter
                1 -> Alignment.Center
                else -> Alignment.BottomCenter
            }
            if (art != null) {
                Image(
                    art, null,
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 7.dp)
                        .fillMaxWidth()
                        .height(9.dp)
                        .alpha(stripness),
                    contentScale = ContentScale.Crop, alignment = bandAlign,
                )
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 7.dp)
                        .fillMaxWidth()
                        .height(9.dp)
                        .alpha(stripness)
                        .background(albumColor(album.id))
                )
            }
            // brillo del borde superior
            Box(Modifier.fillMaxWidth().height(1.dp).alpha(stripness).background(Color(0x44FFFFFF)))

            // pestaña con el artista: izquierda / centro / derecha, con tipografías distintas
            val tabAlign = when (index % 3) {
                0 -> Alignment.TopStart
                1 -> Alignment.TopCenter
                else -> Alignment.TopEnd
            }
            val font = when (index % 3) {
                0 -> FontFamily.Serif
                1 -> FontFamily.SansSerif
                else -> FontFamily.Monospace
            }
            Text(
                if (index % 3 == 1) album.artist.uppercase() else album.artist,
                color = Cream,
                fontFamily = font,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(tabAlign)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .alpha(stripness)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xE61F1B17))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
