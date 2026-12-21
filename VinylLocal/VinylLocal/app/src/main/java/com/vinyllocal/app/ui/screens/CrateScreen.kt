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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlin.math.floor
import kotlin.math.roundToInt

private val Cream = Color(0xFFE8E0D0)

// Proporciones tomadas de la app original (vista desde arriba, en perspectiva)
private const val SIDE_FRAC = 0.63f      // ancho del borde inferior de la portada / ancho de pantalla
private const val TOP_SCALE = 1.17f      // el borde superior de la portada es más ancho (está más cerca)
private const val COVER_ASPECT = 0.82f   // alto / ancho: la portada se ve aplastada
private const val FRONT_TILT = -8f       // la parte de arriba se acerca a la cámara
private const val PERSP_A = 0.0098f      // cuánto se achican las tiras con la distancia (perspectiva)
private const val STEP0 = 22f
private const val LAYER_H = 2.6f             // alto (dp) que suma cada disco ya visto a la pila del frente            // separación (dp) entre las dos primeras tiras de la pila

/**
 * Pantalla 1: caja de discos en 3D, como una caja real vista desde arriba.
 *  - La portada de adelante es el disco actual.
 *  - DETRÁS hay una pila de tiras con todos los discos que faltan: es tan larga como la cantidad
 *    de discos (perspectiva: más lejos = más pequeño) y las paredes del cajón se alargan con ella.
 *  - Los discos ya vistos quedan volteados hacia adelante (tapa oscura + cantos de colores).
 * Desliza arriba/abajo para pasar de disco.
 */
@Composable
fun CrateScreen(
    vm: MainViewModel,
    onOpenTurntable: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (Album) -> Unit,
) {
    val ps by vm.player.state.collectAsState()
    val selected = vm.selectedAlbum
    val nowPlaying = selected?.songs?.getOrNull(ps.index)
    val albums = vm.albums
    val scope = rememberCoroutineScope()
    val woodDark = rememberTexture(R.drawable.tex_wood_dark)
    val woodTable = rememberTexture(R.drawable.tex_wood_table)

    // Posición continua en la caja: 0f = primer álbum, 1f = segundo, ...
    val pos = remember { Animatable(0f) }
    LaunchedEffect(albums.size) {
        if (albums.isNotEmpty() && pos.value > albums.lastIndex) {
            pos.snapTo(albums.lastIndex.toFloat())
        }
    }

    // Pista visual "Desliza" hasta que el usuario mueva la caja por primera vez
    var hintGone by remember { mutableStateOf(false) }
    LaunchedEffect(pos.value) { if (pos.value > 0.3f) hintGone = true }

    // Al cambiar de álbum (p. ej. desde el tocadiscos), la caja se coloca en ese álbum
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
                // Barra superior: ajustes, LCD, Chromecast, play/pausa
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

                    // ---------- geometría ----------
                    val side = minOf(wDp * SIDE_FRAC, (hDp - 120.dp) * 0.5f / COVER_ASPECT)
                    val coverH = side * COVER_ASPECT
                    val yFront0 = hDp - 120.dp                 // frente de la caja (sin discos vistos)
                    val stackH = (minOf(pos.value, 60f) * LAYER_H).dp   // la pila de vistos crece y sube la portada
                    val yFront = yFront0 - stackH              // borde inferior de la portada frontal
                    val frontTop = yFront - coverH
                    val stripW1 = side * TOP_SCALE             // ancho de la 1.ª tira (justo detrás)
                    val stripH1 = 28.dp
                    val yB1 = frontTop + 6.dp                  // borde inferior de la 1.ª tira
                    val dF = STEP0 / PERSP_A                   // distancia (dp) al punto de fuga

                    // perspectiva: k = lugar en la pila (1 = la más cercana). Más lejos = más pequeño y más arriba
                    fun u(k: Float): Float = 1f / (1f + PERSP_A * (k - 1f))
                    fun yBk(k: Float): Dp = yB1 - (dF * (1f - u(k))).dp
                    fun wk(k: Float): Dp = stripW1 * u(k)
                    fun hk(k: Float): Dp = stripH1 * u(k)

                    val n = albums.size
                    val p = pos.value
                    val flipped = floor(p).toInt().coerceIn(0, n)   // discos ya vistos (volteados adelante)

                    Box(Modifier.fillMaxSize().clipToBounds()) {

                        // ---- Cajón: interior oscuro + paredes que se alargan con la pila ----
                        Canvas(Modifier.fillMaxSize().zIndex(-100f)) {
                            val w = size.width
                            val cx = w / 2f
                            val remaining = (n - 1 - p).coerceAtLeast(0f)
                            val kBack = remaining + 1.6f                  // fondo del cajón
                            // dónde se sale de la pantalla por arriba
                            var kClip = 1f
                            while (kClip < kBack && yBk(kClip) > (-30).dp) kClip += 1f
                            val kEnd = minOf(kClip, kBack)
                            val backVisible = kClip >= kBack

                            val ue = u(kEnd)
                            val yBack = yBk(kEnd).toPx()
                            val yTop1 = yB1.toPx()
                            val yBot = (yFront0 + 70.dp).toPx()
                            val gap = 5.dp.toPx()
                            val wallT = 28.dp.toPx()
                            val inBack = wk(kEnd).toPx() / 2f + gap * ue
                            val inTop = stripW1.toPx() / 2f + gap
                            val inBot = (side * 1.18f).toPx() / 2f

                            val interior = Path().apply {
                                moveTo(cx - inBack, yBack); lineTo(cx + inBack, yBack)
                                lineTo(cx + inTop, yTop1); lineTo(cx + inBot, yBot)
                                lineTo(cx - inBot, yBot); lineTo(cx - inTop, yTop1); close()
                            }
                            drawPath(interior, Color(0xFF090604))

                            for (sgn in listOf(-1f, 1f)) {
                                val wall = Path().apply {
                                    moveTo(cx + sgn * (inBack + wallT * ue), yBack)
                                    lineTo(cx + sgn * inBack, yBack)
                                    lineTo(cx + sgn * inTop, yTop1)
                                    lineTo(cx + sgn * inBot, yBot)
                                    lineTo(cx + sgn * (inBot + wallT * 1.15f), yBot)
                                    lineTo(cx + sgn * (inTop + wallT), yTop1)
                                    close()
                                }
                                drawPath(wall, woodTable)
                                drawPath(wall, Color(0x66000000))
                                drawPath(wall, Color(0x22FFFFFF), style = Stroke(2.dp.toPx()))
                            }
                            // pared del fondo: solo si el cajón termina dentro de la pantalla
                            if (backVisible) {
                                val bh = 26.dp.toPx() * ue
                                val bw = inBack + wallT * ue
                                drawRect(
                                    brush = woodTable,
                                    topLeft = Offset(cx - bw, yBack - bh),
                                    size = androidx.compose.ui.geometry.Size(bw * 2f, bh),
                                )
                                drawRect(
                                    color = Color(0x66000000),
                                    topLeft = Offset(cx - bw, yBack - bh),
                                    size = androidx.compose.ui.geometry.Size(bw * 2f, bh),
                                )
                            }
                        }

                        // ---- Portadas y tiras ----
                        if (n > 0) {
                            var i = floor(p).toInt().coerceIn(0, n - 1)
                            while (i < n) {
                                val d = i - p
                                val album = albums[i]

                                val w: Dp
                                val h: Dp
                                val yBottom: Dp
                                val tilt: Float
                                val z: Float
                                var stripness = 0f
                                var backness = 0f
                                when {
                                    d >= 1f -> {                 // en la pila, detrás de la portada
                                        w = wk(d); h = hk(d); yBottom = yBk(d)
                                        tilt = 0f; z = 8f - d * 0.01f; stripness = 1f
                                    }
                                    d > 0f -> {                  // sube de la pila hacia el frente
                                        val t = 1f - d
                                        w = lerp(wk(1f), side, t)
                                        h = lerp(hk(1f), coverH, t)
                                        yBottom = lerp(yBk(1f), yFront, t)
                                        tilt = FRONT_TILT * t
                                        z = 9.5f
                                        stripness = (1f - t / 0.45f).coerceIn(0f, 1f)
                                    }
                                    d == 0f -> {                 // portada frontal
                                        w = side; h = coverH; yBottom = yFront
                                        tilt = FRONT_TILT; z = 9f
                                    }
                                    else -> {                    // se voltea hacia adelante (queda como tapa)
                                        val t = -d
                                        w = lerp(side, side * 1.08f, t)
                                        h = lerp(coverH, 44.dp, t)
                                        yBottom = lerp(yFront, yFront + 44.dp, t)
                                        tilt = FRONT_TILT * (1f - t)
                                        z = 12f
                                        backness = ((t - 0.4f) / 0.4f).coerceIn(0f, 1f)
                                    }
                                }
                                if (d >= 1f && (yBottom - h) < (-60).dp) break   // ya fuera de la pantalla

                                val jitter = ((abs(album.id) % 9).toInt() - 4).dp * stripness
                                val idx = i
                                key(album.id) {
                                    CrateCard(
                                        album = album,
                                        width = w,
                                        height = h,
                                        modifier = Modifier.offset(
                                            x = (wDp - w) / 2 + jitter, y = yBottom - h
                                        ),
                                        tilt = tilt,
                                        z = z,
                                        stripness = stripness,
                                        backness = backness,
                                        highlighted = album.id == selected?.id,
                                    ) {
                                        if (idx == pos.value.roundToInt()) onOpenDetail(album)
                                        else scope.launch { pos.animateTo(idx.toFloat(), spring()) }
                                    }
                                }
                                i++
                            }
                        }

                        // ---- Discos ya vistos: tapa oscura volteada + cantos de colores (delante) ----
                        if (flipped >= 1) {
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
                                // cantos terraceados de los discos anteriores: la pila crece al avanzar
                                val lipTop = (yFront0 + 70.dp).toPx()
                                val gap = (lipTop - (yF + panelH)).coerceAtLeast(0f)
                                val nLayers = minOf(flipped - 1, 60)
                                if (nLayers > 0 && gap > 0f) {
                                    val eh = minOf(6.dp.toPx(), gap / nLayers)
                                    var y = yF + panelH
                                    for (j in 1..nLayers) {
                                        val c = lerpColor(albumColor(albums[flipped - 1 - j].id), Color.Black, 0.45f)
                                        val grow = cw * minOf(0.15f + 0.004f * j, 0.34f)
                                        val edge = Path().apply {
                                            moveTo(x0 - grow, y); lineTo(x0 + cw + grow, y)
                                            lineTo(x0 + cw + grow + eh * 0.3f, y + eh); lineTo(x0 - grow - eh * 0.3f, y + eh)
                                            close()
                                        }
                                        drawPath(edge, c)
                                        drawLine(
                                            color = Color(0x22FFFFFF),
                                            start = Offset(x0 - grow, y), end = Offset(x0 + cw + grow, y),
                                            strokeWidth = 1f,
                                        )
                                        y += eh
                                    }
                                }
                            }
                            // tocar la tapa = volver al disco anterior
                            Box(
                                Modifier
                                    .offset(x = (wDp - side * 1.1f) / 2, y = yFront)
                                    .size(width = side * 1.1f, height = 60.dp)
                                    .zIndex(12.5f)
                                    .clickable { moveTo(-1) }
                            )
                        }

                        // ---- Etiquetas pegadas en las paredes del cajón ----
                        Canvas(
                            Modifier
                                .offset(x = 5.dp, y = yFront0 - 190.dp)
                                .size(width = 22.dp, height = 58.dp)
                                .zIndex(12f)
                        ) {
                            drawRect(Color(0xE6E6DCC6))
                            var x = 3.dp.toPx()
                            var cnt = 0
                            while (x < size.width - 3.dp.toPx()) {
                                val bw = if (cnt % 3 == 0) 2.2.dp.toPx() else 1.1.dp.toPx()
                                drawRect(
                                    Color(0xFF222222),
                                    topLeft = Offset(x, 6.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(bw, size.height - 12.dp.toPx()),
                                )
                                x += bw + 1.6.dp.toPx(); cnt++
                            }
                        }
                        Text(
                            "USED - $5.00",
                            color = Color(0xFF3A3024),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .offset(x = (-33).dp, y = yFront0 + 10.dp)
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
                                .offset(x = wDp - 57.dp, y = yFront0 - 30.dp)
                                .zIndex(12f)
                                .rotate(90f)
                                .background(Color(0xCC8A2B2B))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )

                        // ---- Pista "Desliza" (solo la primera vez) ----
                        if (!hintGone && albums.size > 1) {
                            Text(
                                "↑  Desliza",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .offset(x = (wDp - 120.dp) / 2, y = frontTop + coverH / 2)
                                    .zIndex(14f)
                                    .width(120.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xB3000000))
                                    .padding(vertical = 8.dp),
                            )
                        }

                        // ---- Borde frontal del cajón con el título del álbum ----
                        if (albums.isNotEmpty()) {
                            val front = albums[p.roundToInt().coerceIn(0, albums.lastIndex)]
                            // "+ Favorito" (como "+ Collect" del original)
                            val fav = front.id.toString() in vm.favorites
                            Text(
                                if (fav) "✓  Favorito" else "+  Favorito",
                                color = if (fav) LcdGreen else Cream,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .offset(x = (wDp - 120.dp) / 2, y = yFront + 18.dp)
                                    .zIndex(14f)
                                    .width(120.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xCC111111))
                                    .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(50))
                                    .clickable { vm.toggleFavorite(front) }
                                    .padding(vertical = 8.dp),
                            )
                            Box(
                                Modifier
                                    .offset(x = 0.dp, y = yFront0 + 70.dp)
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
                                        "${front.artist} · ${p.roundToInt() + 1}/${albums.size}",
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
 * Portada del frente (stripness = 0), tira de la pila (stripness = 1) o tapa volteada (backness).
 * La tira es el disco visto de canto: cuerpo oscuro, franja de la portada y pestaña con el artista.
 */
@Composable
private fun CrateCard(
    album: Album,
    width: Dp,
    height: Dp,
    modifier: Modifier,
    tilt: Float,
    z: Float,
    stripness: Float,
    backness: Float,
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
                if (stripness < 0.2f && backness < 0.2f) {
                    Text(
                        album.title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                        textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        // reverso oscuro cuando la portada se voltea hacia adelante
        if (backness > 0f) {
            Box(Modifier.fillMaxSize().alpha(backness).background(Color(0xFF1E1E1E)))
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
                        .padding(bottom = 6.dp)
                        .fillMaxWidth()
                        .height(5.dp)
                        .alpha(stripness),
                    contentScale = ContentScale.Crop, alignment = bandAlign,
                )
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 6.dp)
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
                fontSize = 12.sp,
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
