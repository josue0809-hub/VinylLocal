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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val Cream = Color(0xFFE8E0D0)

// Proporciones tomadas de la app original (vista desde arriba, en perspectiva)
private const val SIDE_FRAC = 0.63f      // ancho del borde inferior de la portada / ancho de pantalla
private const val TOP_SCALE = 1.17f      // el borde superior de la portada es más ancho (está más cerca)
private const val COVER_ASPECT = 0.82f   // alto / ancho: la portada se ve aplastada
private const val FRONT_TILT = -8f       // la parte de arriba se acerca a la cámara

/**
 * Pantalla 1: caja de discos en 3D.
 * Desliza arriba/abajo: la portada del frente se voltea hacia la pila (las ya vistas
 * quedan como tiras finas con su pestaña de artista) y aparece la siguiente.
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

    // Al cambiar de álbum (p. ej. desde el tocadiscos), la pila se coloca en ese álbum
    LaunchedEffect(selected?.id, albums.size) {
        val i = albums.indexOfFirst { it.id == selected?.id }
        if (i >= 0 && i != pos.value.roundToInt()) pos.animateTo(i.toFloat(), spring())
    }

    // Control remoto (TV box): ↑↓ cambia de álbum, OK reproduce / abre el tocadiscos, → tocadiscos, Menú ajustes
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun moveTo(delta: Int) {
        if (albums.isEmpty()) return
        val target = (pos.targetValue.roundToInt() + delta).coerceIn(0, albums.lastIndex)
        scope.launch { pos.animateTo(target.toFloat(), spring()) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(woodDark)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.DirectionDown -> { moveTo(1); true }
                    Key.DirectionUp -> { moveTo(-1); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (albums.isNotEmpty()) {
                            val a = albums[pos.value.roundToInt().coerceIn(0, albums.lastIndex)]
                            if (a.id == selected?.id) onOpenTurntable() else vm.playAlbum(a)
                        }
                        true
                    }
                    Key.DirectionRight -> { if (selected != null) onOpenTurntable(); true }
                    Key.Menu -> { onOpenSettings(); true }
                    else -> false
                }
            }
    ) {
        // viñeta oscura arriba y abajo
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x88000000), Color.Transparent, Color.Transparent, Color(0x88000000))
                    )
                )
        )

        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                // Barra superior: ajustes, LCD, play/pausa
                Row(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton("⚙", size = 52.dp, onClick = onOpenSettings)
                    Spacer(Modifier.width(10.dp))
                    LcdDisplay(
                        text = nowPlaying?.title ?: "Elige un disco",
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    CastButton(modifier = Modifier.padding(end = 10.dp))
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
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .pointerInput(albums.size) {
                            val stepPx = 70.dp.toPx()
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

                    val side = minOf(wDp * SIDE_FRAC, (hDp - 120.dp) * 0.5f / COVER_ASPECT)  // ancho del borde inferior de la portada
                    val coverH = side * COVER_ASPECT            // alto aparente de la portada
                    val yFront = hDp - 120.dp                   // borde inferior de la portada frontal
                    val frontTop = yFront - coverH
                    val stripH = 30.dp
                    val step = 20.dp                            // separación entre tiras (pila densa)
                    val pileBottom = frontTop + 8.dp            // borde inferior de la 1.ª tira
                    val maxStrips = ((pileBottom - stripH) / step + 1f).toInt().coerceIn(3, 30)

                    Box(Modifier.fillMaxSize()) {

                        // ---- Cajón: interior oscuro y paredes de madera en perspectiva ----
                        Canvas(Modifier.fillMaxSize().zIndex(-100f)) {
                            val w = size.width
                            val topY = (frontTop - 26.dp).toPx()
                            val botY = (yFront + 70.dp).toPx()

                            val interior = Path().apply {
                                moveTo(w * 0.12f, topY); lineTo(w * 0.88f, topY)
                                lineTo(w * 0.915f, botY); lineTo(w * 0.085f, botY); close()
                            }
                            drawPath(interior, Color(0xFF090604))

                            val left = Path().apply {
                                moveTo(w * 0.05f, topY); lineTo(w * 0.12f, topY)
                                lineTo(w * 0.085f, botY); lineTo(0f, botY); close()
                            }
                            val right = Path().apply {
                                moveTo(w * 0.95f, topY); lineTo(w * 0.88f, topY)
                                lineTo(w * 0.915f, botY); lineTo(w, botY); close()
                            }
                            for (wall in listOf(left, right)) {
                                drawPath(wall, woodDark)
                                drawPath(wall, Color(0x55000000))
                                drawPath(wall, Color(0x22FFFFFF), style = Stroke(2.dp.toPx()))
                            }
                            // travesaño del fondo
                            drawRect(
                                color = Color(0xFF1A120B),
                                topLeft = Offset(w * 0.05f, topY - 8.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(w * 0.90f, 8.dp.toPx()),
                            )
                        }

                        // ---- Portadas y tiras ----
                        if (albums.isNotEmpty()) {
                            val p = pos.value
                            val lo = (floor(p).toInt() - maxStrips - 1).coerceAtLeast(0)
                            val hi = (ceil(p).toInt() + 1).coerceAtMost(albums.lastIndex)
                            val stripW = side * TOP_SCALE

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
                                        w = side; h = coverH; yBottom = yFront
                                        tilt = FRONT_TILT; z = 9f - d; stripness = 0f
                                    }
                                    d > -1f -> {                 // volteándose hacia la pila
                                        val t = -d
                                        w = lerp(side, stripW, t)
                                        h = lerp(coverH, stripH, t)
                                        yBottom = lerp(yFront, pileBottom, t)
                                        tilt = FRONT_TILT * (1f - t)
                                        z = 10f
                                        stripness = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
                                    }
                                    else -> {                    // ya en la pila, como tira
                                        val k = -d
                                        w = (stripW * (1f - 0.0075f * (k - 1f))).coerceAtLeast(side)
                                        h = stripH
                                        yBottom = pileBottom - step * (k - 1f)
                                        tilt = 0f; z = -k; stripness = 1f
                                    }
                                }
                                val alpha = if (d <= -1f) (maxStrips + 0.5f + d).coerceIn(0f, 1f) else 1f
                                // las tiras no quedan perfectamente alineadas (aspecto orgánico)
                                val jitter = ((abs(album.id) % 9).toInt() - 4).dp * stripness

                                key(album.id) {
                                    CrateCard(
                                        album = album,
                                        width = w,
                                        height = h,
                                        modifier = Modifier.offset(
                                            x = (wDp - w) / 2 + jitter, y = yBottom - h
                                        ),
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
                            val panelH = 44.dp.toPx()
                            val panel = Path().apply {
                                moveTo(x0, yF); lineTo(x0 + cw, yF)
                                lineTo(x0 + cw * 1.15f, yF + panelH); lineTo(x0 - cw * 0.15f, yF + panelH)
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
                                val grow = cw * (0.15f + 0.012f * (n + 1))
                                val eh = 6.dp.toPx()
                                val edge = Path().apply {
                                    moveTo(x0 - grow, y); lineTo(x0 + cw + grow, y)
                                    lineTo(x0 + cw + grow + eh * 0.3f, y + eh); lineTo(x0 - grow - eh * 0.3f, y + eh)
                                    close()
                                }
                                drawPath(edge, c)
                                y += eh
                            }
                        }

                        // ---- Etiquetas pegadas en las paredes del cajón ----
                        Canvas(
                            Modifier
                                .offset(x = 5.dp, y = yFront - 190.dp)
                                .size(width = 22.dp, height = 58.dp)
                                .zIndex(12f)
                        ) {
                            drawRect(Color(0xE6E6DCC6))
                            var x = 3.dp.toPx()
                            var n = 0
                            while (x < size.width - 3.dp.toPx()) {
                                val bw = if (n % 3 == 0) 2.2.dp.toPx() else 1.1.dp.toPx()
                                drawRect(
                                    Color(0xFF222222),
                                    topLeft = Offset(x, 6.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(bw, size.height - 12.dp.toPx()),
                                )
                                x += bw + 1.6.dp.toPx(); n++
                            }
                        }
                        Text(
                            "USED - $5.00",
                            color = Color(0xFF3A3024),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .offset(x = (-33).dp, y = yFront + 10.dp)
                                .zIndex(12f)
                                .rotate(-90f)
                                .background(Color(0xDDE6DCC6))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                        Text(
                            "VINYL LOCAL",
                            color = Color(0xFFE8E0D0),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .offset(x = wDp - 57.dp, y = yFront - 30.dp)
                                .zIndex(12f)
                                .rotate(90f)
                                .background(Color(0xCC8A2B2B))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )

                        // ---- Borde frontal del cajón con el título del álbum ----
                        if (albums.isNotEmpty()) {
                            val front = albums[pos.value.roundToInt().coerceIn(0, albums.lastIndex)]
                            Box(
                                Modifier
                                    .offset(x = 0.dp, y = yFront + 70.dp)
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .zIndex(13f)
                                    .background(woodTable),
                            ) {
                                Box(Modifier.fillMaxSize().background(Color(0x77000000)))
                                Column(
                                    Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 76.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        front.title, color = Cream, fontSize = 14.sp,
                                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        "${front.artist} · ${pos.value.roundToInt() + 1}/${albums.size}",
                                        color = Color(0xFFBBAA99), fontSize = 11.sp,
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
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                size = 52.dp,
            ) { vm.playAllShuffled() }
            RoundButton(
                "◉",
                enabled = selected != null,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                size = 52.dp,
                onClick = onOpenTurntable,
            )
        }
    }
}

/**
 * Portada del frente (stripness = 0) o tira fina de la pila (stripness = 1):
 * cuerpo oscuro, franja de la portada y pestaña con el artista.
 */
@Composable
private fun CrateCard(
    album: Album,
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
    val shape = RoundedCornerShape(if (stripness > 0.5f) 2.dp else 3.dp)
    // posición de la pestaña y de la franja: estable por álbum (no cambia al reordenar)
    val slot = (abs(album.id) % 3).toInt()

    Box(
        modifier
            .zIndex(z)
            .width(width)
            .height(height)
            .graphicsLayer {
                rotationX = tilt
                cameraDistance = 2.4f * density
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
        // Portada completa, aplastada como si se viera desde arriba
        if (art != null) {
            Image(
                art, null, Modifier.fillMaxSize(),
                contentScale = if (stripness < 1f) ContentScale.FillBounds else ContentScale.Crop,
                alignment = Alignment.TopCenter,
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

            // franja delgada con colores de la portada (en la parte visible de la tira)
            val bandAlign = when (slot) {
                0 -> Alignment.TopCenter
                1 -> Alignment.Center
                else -> Alignment.BottomCenter
            }
            if (art != null) {
                Image(
                    art, null,
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 8.dp)
                        .fillMaxWidth()
                        .height(5.dp)
                        .alpha(stripness),
                    contentScale = ContentScale.Crop, alignment = bandAlign,
                )
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 8.dp)
                        .fillMaxWidth()
                        .height(5.dp)
                        .alpha(stripness)
                        .background(albumColor(album.id))
                )
            }
            // brillo del borde superior
            Box(Modifier.fillMaxWidth().height(1.dp).alpha(stripness).background(Color(0x44FFFFFF)))

            // pestaña con el artista: izquierda / centro / derecha, tipografías distintas
            val tabAlign = when (slot) {
                0 -> Alignment.TopStart
                1 -> Alignment.TopCenter
                else -> Alignment.TopEnd
            }
            val font = when ((abs(album.id) / 3 % 3).toInt()) {
                0 -> FontFamily.Serif
                1 -> FontFamily.SansSerif
                else -> FontFamily.Monospace
            }
            Text(
                if (font == FontFamily.SansSerif) album.artist.uppercase() else album.artist,
                color = Cream,
                fontFamily = font,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(tabAlign)
                    .padding(horizontal = 12.dp, vertical = 1.dp)
                    .alpha(stripness)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(Color(0xEE1F1B17))
                    .padding(horizontal = 9.dp, vertical = 1.dp),
            )
        }
    }
}
