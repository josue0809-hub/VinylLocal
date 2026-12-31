package com.vinyllocal.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.R
import com.vinyllocal.app.data.Album
import com.vinyllocal.app.player.PlayerState
import com.vinyllocal.app.data.Song
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Geometría del tocadiscos (proporciones del ancho/alto de la placa metálica)
private const val PIVOT_X = 0.80f
private const val PIVOT_Y = 0.20f
private const val DISC_X = 0.07f
private const val DISC_Y = 0.47f
private const val DISC_R = 0.51f
private const val ARM_LEN = 0.65f
private const val ARM_REST_DIR = 95f

// Tramo del disco que recorre la aguja: empieza en el surco exterior (R_OUT) y baja R_SPAN hacia el centro.
// R_OUT es algo menor que el borde para que el cabezal no choque con el panel de controles.
private const val R_OUT = 0.90f
private const val R_SPAN = 0.47f

/** Reparto del disco entre las pistas: cada banda mide en proporción a su duración. */
private class RecordMap(private val songs: List<Song>) {
    private val total = songs.sumOf { it.durationMs }.coerceAtLeast(1L).toFloat()
    private val starts = FloatArray(songs.size)

    init {
        var acc = 0f
        songs.forEachIndexed { i, s -> starts[i] = acc; acc += s.durationMs / total }
    }

    /** Posición en el disco (0 = borde exterior, 1 = centro) de una pista y su progreso. */
    fun fractionOf(index: Int, progress: Float): Float =
        if (songs.isEmpty()) 0f
        else (starts[index.coerceIn(0, songs.lastIndex)] +
            progress * songs[index.coerceIn(0, songs.lastIndex)].durationMs / total).coerceIn(0f, 1f)

    /** Pista (y progreso dentro de ella) que corresponde a una fracción del disco. */
    fun trackAt(fraction: Float): Pair<Int, Float> {
        val f = fraction.coerceIn(0f, 0.9999f)
        var lo = 0
        var hi = songs.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= f) lo = mid else hi = mid - 1
        }
        val dur = (songs[lo].durationMs / total).coerceAtLeast(1e-6f)
        return lo to ((f - starts[lo]) / dur).coerceIn(0f, 1f)
    }

    /** Surcos que separan las pistas (como fracción del radio del disco). */
    fun separators(): List<Float> =
        if (songs.size in 2..40) (1 until songs.size).map { R_OUT - R_SPAN * starts[it] }
        else emptyList()
}

/** Distancia del punto p al segmento a-b. */
private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val abx = b.x - a.x
    val aby = b.y - a.y
    val len2 = abx * abx + aby * aby
    val t = if (len2 == 0f) 0f
    else (((p.x - a.x) * abx + (p.y - a.y) * aby) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * abx), p.y - (a.y + t * aby))
}

/** Distancia (px) de la aguja al centro del disco para una dirección del brazo. */
private fun stylusRadius(w: Float, h: Float, dirDeg: Float): Float {
    val rad = Math.toRadians(dirDeg.toDouble())
    val sx = w * PIVOT_X + w * ARM_LEN * cos(rad).toFloat()
    val sy = h * PIVOT_Y + w * ARM_LEN * sin(rad).toFloat()
    return hypot(sx - w * DISC_X, sy - h * DISC_Y)
}

/**
 * Dirección (grados, horario en pantalla, 0° = derecha) de la base del brazo hacia la aguja.
 * progress = null -> brazo en reposo, fuera del disco.
 * Con progreso, la aguja recorre el disco desde el surco exterior hasta el interior.
 */
private fun armDirection(w: Float, h: Float, progress: Float?): Float {
    if (progress == null) return ARM_REST_DIR
    val px = w * PIVOT_X; val py = h * PIVOT_Y
    val cx = w * DISC_X; val cy = h * DISC_Y
    val rv = w * DISC_R
    val len = w * ARM_LEN
    val r = rv * (R_OUT - R_SPAN * progress)
    val dx = cx - px; val dy = cy - py
    val d = sqrt(dx * dx + dy * dy)
    val alpha = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    val cosPhi = ((len * len + d * d - r * r) / (2f * len * d)).coerceIn(-1f, 1f)
    val phi = Math.toDegrees(acos(cosPhi).toDouble()).toFloat()
    return alpha - phi
}

/** Pantalla 2: tocadiscos (arriba, metal) + mesa de madera con los discos (abajo). */
@Composable
fun TurntableScreen(vm: MainViewModel, onOpenDetail: () -> Unit = {}, onBack: () -> Unit) {
    val album = vm.selectedAlbum ?: return
    val ps by vm.player.state.collectAsState()

    // TV box / pantalla horizontal: el tornamesa completo + la tapa del álbum
    val cfg = LocalConfiguration.current
    if (cfg.screenWidthDp > cfg.screenHeightDp * 1.25f) {
        TvTurntable(vm, album, ps, onBack)
        return
    }

    val index = ps.index.coerceIn(0, album.songs.lastIndex)
    val song = album.songs[index]
    val tint = remember(album.id) { vinylTint(album.id) }
    val metal = rememberTexture(R.drawable.tex_metal)
    val wood = rememberTexture(R.drawable.tex_wood_table)
    val silver = ImageBitmap.imageResource(R.drawable.tex_silver)
    val chrome: Brush = remember(silver) { ShaderBrush(ImageShader(silver, TileMode.Mirror, TileMode.Mirror)) }
    val armImg = ImageBitmap.imageResource(R.drawable.tonearm)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // Mapa del disco, y estado del brazo que el usuario puede mover
    val recMap = remember(album) { RecordMap(album.songs) }
    val seps = remember(recMap) { recMap.separators() }
    var userDir by remember { mutableStateOf<Float?>(null) }   // dirección mientras lo arrastra
    var lifted by remember { mutableStateOf(false) }            // brazo levantado (en reposo)
    var preview by remember { mutableStateOf<Int?>(null) }      // pista bajo la aguja al arrastrar
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(ps.isPlaying) { if (ps.isPlaying) lifted = false }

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

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF1B1209))
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { handleTurntableKey(vm, it) }
    ) {

        // ================= Placa metálica =================
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1.25f)
                .background(metal)
        ) {
            val wDp = maxWidth
            val hDp = maxHeight
            val rv = wDp * DISC_R

            val overall = if (ps.hasQueue && !lifted) recMap.fractionOf(index, ps.progress) else null
            val dirTarget = armDirection(wDp.value, hDp.value, overall)
            val armAnim = remember { Animatable(dirTarget) }
            LaunchedEffect(dirTarget, userDir) {
                val u = userDir
                if (u != null) armAnim.snapTo(u) else armAnim.animateTo(dirTarget, tween(600))
            }
            val dir = armAnim.value
            val dirState = rememberUpdatedState(dir)

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(album) {
                        var grabbing = false

                        fun finish() {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val d = userDir
                            if (d != null) {
                                val r = stylusRadius(w, h, d)
                                val rv = w * DISC_R
                                if (r <= rv * 0.97f && r >= rv * 0.40f) {
                                    // aguja sobre el disco: suena la pista de ese surco
                                    val frac = ((R_OUT - r / rv) / R_SPAN).coerceIn(0f, 1f)
                                    val (idx, prog) = recMap.trackAt(frac)
                                    lifted = false
                                    vm.player.seekTo(idx, (prog * album.songs[idx].durationMs).toLong())
                                } else {
                                    // fuera del disco: aguja en reposo y música en pausa
                                    lifted = true
                                    vm.player.pause()
                                }
                            }
                            userDir = null
                            preview = null
                        }

                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val pivot = Offset(w * PIVOT_X, h * PIVOT_Y)
                                val rad = Math.toRadians(dirState.value.toDouble())
                                val tip = Offset(
                                    pivot.x + w * ARM_LEN * cos(rad).toFloat(),
                                    pivot.y + w * ARM_LEN * sin(rad).toFloat(),
                                )
                                grabbing = distToSegment(start, pivot, tip) < 56.dp.toPx()
                                if (grabbing) {
                                    userDir = dirState.value
                                    vm.player.pause()           // al levantar la aguja se corta el sonido
                                }
                            },
                            onDragEnd = { if (grabbing) finish(); grabbing = false },
                            onDragCancel = { if (grabbing) finish(); grabbing = false },
                        ) { change, _ ->
                            if (grabbing) {
                                change.consume()
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val pivot = Offset(w * PIVOT_X, h * PIVOT_Y)
                                val ang = Math.toDegrees(
                                    atan2(change.position.y - pivot.y, change.position.x - pivot.x).toDouble()
                                ).toFloat()
                                val centerDir = Math.toDegrees(
                                    atan2(h * DISC_Y - pivot.y, w * DISC_X - pivot.x).toDouble()
                                ).toFloat()
                                val d = ang.coerceIn(ARM_REST_DIR - 3f, centerDir + 4f)
                                userDir = d

                                // pista que hay bajo la aguja (vista previa en el LCD)
                                val r = stylusRadius(w, h, d)
                                val rv = w * DISC_R
                                val newPreview =
                                    if (r <= rv * 0.97f && r >= rv * 0.40f) {
                                        recMap.trackAt(((R_OUT - r / rv) / R_SPAN).coerceIn(0f, 1f)).first
                                    } else null
                                if (newPreview != preview) {
                                    if (newPreview != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    preview = newPreview
                                }
                            }
                        }
                    }
            ) {

                // Plato, base del brazo y detalles (parte fija)
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val c = Offset(w * DISC_X, h * DISC_Y)
                    val rr = w * DISC_R

                    // placa plateada (textura) + cepillado fino encima
                    drawImage(
                        image = silver,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                    drawRect(brush = metal, alpha = 0.22f)

                    // sombreado general de la placa
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x55000000))
                        )
                    )
                    // reflejo diagonal de luz sobre el metal
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color(0x40FFFFFF), Color.Transparent, Color(0x26FFFFFF)),
                            start = Offset(0f, 0f), end = Offset(w, h),
                        )
                    )

                    // base del brazo (motor)
                    val base = Offset(w * PIVOT_X, h * PIVOT_Y)
                    drawCircle(color = Color(0x55000000), radius = w * 0.205f, center = base + Offset(4f, 6f))
                    drawCircle(color = Color(0xFF1B1B1B), radius = w * 0.19f, center = base)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF444444), Color(0xFF151515)), center = base, radius = w * 0.17f
                        ),
                        radius = w * 0.17f, center = base,
                    )
                    drawCircle(color = Color(0xFF0E0E0E), radius = w * 0.11f, center = base)

                    // plato: sombra + aro de aluminio + puntos estroboscópicos
                    drawCircle(color = Color(0x66000000), radius = rr * 1.24f, center = c + Offset(0f, rr * 0.03f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFC4C4C4), Color(0xFF6C6C6C)), center = c, radius = rr * 1.2f
                        ),
                        radius = rr * 1.2f, center = c,
                    )
                    val dots = 120
                    val dotRing = rr * 1.12f
                    for (i in 0 until dots) {
                        val a = i * (2.0 * PI / dots)
                        val p = Offset(c.x + dotRing * cos(a).toFloat(), c.y + dotRing * sin(a).toFloat())
                        drawCircle(color = Color(0xFF1C1C1C), radius = w * 0.0075f, center = p)
                        drawCircle(color = Color(0x55FFFFFF), radius = w * 0.0035f, center = p + Offset(-1f, -1f))
                    }
                    drawCircle(color = Color(0xFF262626), radius = rr * 1.045f, center = c)

                    // interruptor de velocidad (abajo al centro)
                    drawCircle(color = Color(0xFF3A3A3A), radius = w * 0.03f, center = Offset(w * 0.32f, h * 0.945f))
                    drawCircle(color = Color(0xFFD0D0D0), radius = w * 0.022f, center = Offset(w * 0.32f, h * 0.945f))
                    drawCircle(color = Color(0xFF6A6A6A), radius = w * 0.022f, center = Offset(w * 0.38f, h * 0.945f))
                }

                // Vinilo (gira)
                Vinyl(
                    size = rv * 2,
                    color = tint,
                    rotation = rotation.value,
                    separators = seps,
                    modifier = Modifier.offset(x = wDp * DISC_X - rv, y = hDp * DISC_Y - rv),
                )

                // Brazo cromado con la textura plateada
                Canvas(Modifier.fillMaxSize().zIndex(10f)) {
                    val w = size.width
                    val h = size.height
                    drawTonearmImage(armImg, Offset(w * PIVOT_X, h * PIVOT_Y), w * ARM_LEN, dir)
                }

                // Etiqueta "USED"
                Text(
                    "USED",
                    color = Color(0xCC40342A),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .offset(x = wDp * 0.84f, y = hDp * 0.60f)
                        .rotate(-4f)
                        .background(Color(0xDDD8CDB5))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )

                // Volver + Chromecast
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton("‹", size = 44.dp, onClick = onBack)
                    CastButton(size = 44.dp)
                }

                // Panel de control + LCD
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF5A5A5A), Color(0xFF3C3C3C))))
                            .border(1.dp, Color(0xFF787878), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            PanelButton("❚❚", ledOn = !ps.isPlaying && ps.hasQueue, ledColor = LedRed) {
                                vm.player.pause()
                            }
                            PanelButton("▶", ledOn = ps.isPlaying, ledColor = LedGreen) {
                                vm.player.resume()
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LcdDisplay(
                        text = "${(preview ?: index) + 1}. ${album.songs[preview ?: index].title}",
                        modifier = Modifier.width(wDp * 0.56f),
                    )
                    ps.audioInfo?.let {
                        Text(
                            it, color = LcdGreen.copy(alpha = 0.85f), fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        // ================= Mesa de madera con los discos =================
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(wood)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0x88000000))))
            )
            Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                // La tapa del álbum que suena, sobre la mesa (como en la app original).
                // Desliza a los lados = pista anterior / siguiente. Tocarla abre el detalle.
                val coverArt = rememberAlbumArt(song, 768)
                var dragX by remember { mutableStateOf(0f) }
                BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 6.dp)) {
                    val coverSize = minOf(maxWidth * 0.86f, maxHeight * 0.94f)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(coverSize)
                                .rotate(-1.2f)
                                .shadow(18.dp, RoundedCornerShape(2.dp))
                                .clip(RoundedCornerShape(2.dp))
                                .background(albumColor(album.id))
                                .pointerInput(album) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (dragX > 90f) vm.player.previous()
                                            else if (dragX < -90f) vm.player.next()
                                            dragX = 0f
                                        },
                                        onDragCancel = { dragX = 0f },
                                    ) { change, dx ->
                                        change.consume()
                                        dragX += dx
                                    }
                                }
                                .clickable { onOpenDetail() }
                        ) {
                            if (coverArt != null) {
                                Image(coverArt, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                    }
                }

                // Mezclar y siguiente (abajo a la izquierda)
                Row(
                    Modifier.align(Alignment.BottomStart).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RoundButton("⇄", active = ps.shuffle, size = 48.dp) { vm.player.toggleShuffle() }
                    RoundButton("⏭", size = 48.dp) { vm.player.next() }
                }
                // Ir a la caja (abajo a la derecha)
                RoundButton(
                    "◉",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                    size = 48.dp,
                    onClick = onBack,
                )
            }
        }
    }
}


/** Teclas del control remoto del TV box en la pantalla del tocadiscos. */
private fun handleTurntableKey(vm: MainViewModel, e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when (e.key) {
        Key.DirectionRight -> { vm.player.next(); true }               // pista siguiente
        Key.DirectionLeft -> { vm.player.previous(); true }            // pista anterior
        Key.DirectionDown -> { vm.playRelativeAlbum(1); true }         // álbum siguiente
        Key.DirectionUp -> { vm.playRelativeAlbum(-1); true }          // álbum anterior
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { vm.player.toggle(); true }
        else -> false
    }
}

/** Igual que armDirection pero con la geometría dada (p = eje del brazo, c = centro del disco). */
private fun armDirGeo(p: Offset, c: Offset, rv: Float, len: Float, progress: Float?, restDeg: Float): Float {
    if (progress == null) return restDeg
    val r = rv * (R_OUT - R_SPAN * progress)
    val dx = c.x - p.x
    val dy = c.y - p.y
    val d = sqrt(dx * dx + dy * dy)
    val alpha = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    val cosPhi = ((len * len + d * d - r * r) / (2f * len * d)).coerceIn(-1f, 1f)
    val phi = Math.toDegrees(acos(cosPhi).toDouble()).toFloat()
    return alpha - phi
}

/**
 * Brazo cromado: contrapeso cilíndrico, tubo en S, cabezal y capuchón del eje.
 * `chrome` es el pincel con la textura plateada; encima se pintan sombras y brillos
 * para que se lea como metal pulido y redondeado. u = unidad de escala.
 */
private fun DrawScope.drawTonearm(p: Offset, len: Float, u: Float, dirDeg: Float, chrome: Brush) {
    // sombreado de cilindro: oscuro en los bordes, brillo hacia el lado de la luz
    fun cyl(x0: Float, x1: Float) = Brush.horizontalGradient(
        listOf(Color(0xCC121212), Color(0x00FFFFFF), Color(0x77FFFFFF), Color(0x00FFFFFF), Color(0xCC121212)),
        startX = x0, endX = x1,
    )

    rotateScope(degrees = dirDeg - 90f, pivot = p) {
        // contrapeso (cilindro cromado con anillos)
        val wl = u * 0.17f
        val ww = u * 0.07f
        val cwTop = Offset(p.x - ww, p.y - wl)
        val cwSize = Size(ww * 2f, wl)
        drawRoundRect(brush = chrome, topLeft = cwTop, size = cwSize, cornerRadius = CornerRadius(u * 0.02f))
        drawRoundRect(brush = cyl(p.x - ww, p.x + ww), topLeft = cwTop, size = cwSize, cornerRadius = CornerRadius(u * 0.02f))
        for (f in listOf(0.18f, 0.5f, 0.82f)) {          // ranuras del contrapeso
            drawRect(
                color = Color(0x55000000),
                topLeft = Offset(p.x - ww, p.y - wl + wl * f), size = Size(ww * 2f, u * 0.006f),
            )
        }
        drawRect(
            color = Color(0xFF1E1E1E),
            topLeft = Offset(p.x - ww * 1.05f, p.y - u * 0.02f), size = Size(ww * 2.1f, u * 0.035f),
        )

        // tubo en S
        val arm = Path().apply {
            moveTo(p.x, p.y)
            cubicTo(
                p.x + len * 0.08f, p.y + len * 0.35f,
                p.x - len * 0.10f, p.y + len * 0.65f,
                p.x, p.y + len,
            )
        }
        translate(left = 5f, top = 8f) {
            drawPath(arm, Color(0x66000000), style = Stroke(u * 0.036f, cap = StrokeCap.Round))
        }
        drawPath(arm, Color(0xFF3A3A3A), style = Stroke(u * 0.033f, cap = StrokeCap.Round))   // borde oscuro
        drawPath(arm, chrome, style = Stroke(u * 0.026f, cap = StrokeCap.Round))             // textura plateada
        drawPath(arm, Color(0x33000000), style = Stroke(u * 0.026f, cap = StrokeCap.Round))  // baja el brillo base
        translate(left = u * 0.006f, top = u * 0.004f) {                                      // lado en sombra
            drawPath(arm, Color(0x66000000), style = Stroke(u * 0.007f, cap = StrokeCap.Round))
        }
        translate(left = -u * 0.005f, top = -u * 0.004f) {                                    // brillo especular
            drawPath(arm, Color.White.copy(alpha = 0.9f), style = Stroke(u * 0.0065f, cap = StrokeCap.Round))
        }

        // cabezal cromado + cápsula + palanca
        val hx = p.x - u * 0.05f
        val hy = p.y + len - u * 0.02f
        val hs = Size(u * 0.1f, u * 0.13f)
        drawRoundRect(brush = chrome, topLeft = Offset(hx, hy), size = hs, cornerRadius = CornerRadius(u * 0.015f))
        drawRoundRect(brush = cyl(hx, hx + u * 0.1f), topLeft = Offset(hx, hy), size = hs, cornerRadius = CornerRadius(u * 0.015f))
        drawRoundRect(
            color = Color(0xFF2E2E2E), topLeft = Offset(hx, hy), size = hs,
            cornerRadius = CornerRadius(u * 0.015f), style = Stroke(u * 0.004f),
        )
        drawRect(
            color = Color(0xFF232323),
            topLeft = Offset(hx + u * 0.012f, hy + u * 0.085f), size = Size(u * 0.076f, u * 0.05f),
        )
        drawLine(
            color = Color(0xFFD8D8D8),
            start = Offset(p.x + u * 0.045f, p.y + len),
            end = Offset(p.x + u * 0.09f, p.y + len + u * 0.07f),
            strokeWidth = u * 0.012f, cap = StrokeCap.Round,
        )
    }

    // capuchón del eje (cromado, con reflejo)
    val cap = u * 0.055f
    drawCircle(color = Color(0x66000000), radius = cap * 1.1f, center = p + Offset(3f, 5f))
    drawCircle(brush = chrome, radius = cap, center = p)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0x88FFFFFF), Color(0x00FFFFFF), Color(0x99000000)),
            center = p - Offset(cap * 0.25f, cap * 0.25f), radius = cap * 1.3f,
        ),
        radius = cap, center = p,
    )
    drawCircle(color = Color(0xFF2A2A2A), radius = cap, center = p, style = Stroke(u * 0.006f))
    drawCircle(color = Color(0xFF555555), radius = u * 0.02f, center = p)
}

// Foto real del brazo (tonearm.png, 194x1004): puntos de referencia en píxeles de esa imagen
private const val ARM_IMG_PIVOT_X = 106.4f    // centro del botón plateado del eje
private const val ARM_IMG_PIVOT_Y = 240.1f
private const val ARM_IMG_LEN = 742.6f      // distancia del eje a la punta de la aguja
private const val ARM_IMG_DIR = 93.33f      // dirección eje -> aguja dentro de la imagen (grados)

/**
 * Dibuja la foto del brazo girada alrededor de su eje p, de modo que la aguja quede a
 * `len` del eje y en la dirección `dirDeg` (la misma geometría que usa el resto de la pantalla).
 */
private fun DrawScope.drawTonearmImage(img: ImageBitmap, p: Offset, len: Float, dirDeg: Float) {
    val k = len / ARM_IMG_LEN
    val dst = IntSize((img.width * k).roundToInt(), (img.height * k).roundToInt())
    val x = (p.x - ARM_IMG_PIVOT_X * k).roundToInt()
    val y = (p.y - ARM_IMG_PIVOT_Y * k).roundToInt()
    rotateScope(degrees = dirDeg - ARM_IMG_DIR, pivot = p) {
        // sombra suave sobre la placa (varias capas desplazadas = efecto desenfocado)
        val dx = (10f * k + 3f).roundToInt()
        val dy = (16f * k + 5f).roundToInt()
        for ((i, alpha) in listOf(0.22f, 0.16f, 0.10f, 0.06f).withIndex()) {
            val grow = i * 2
            drawImage(
                image = img,
                dstOffset = IntOffset(x + dx + grow, y + dy + grow),
                dstSize = dst,
                colorFilter = ColorFilter.tint(Color.Black.copy(alpha = alpha)),
                filterQuality = FilterQuality.Medium,
            )
        }
        drawImage(
            image = img,
            dstOffset = IntOffset(x, y),
            dstSize = dst,
            filterQuality = FilterQuality.High,
        )
    }
}

/**
 * Diseño para TV box / pantallas 16:9: el tornamesa COMPLETO (proporción del Pioneer de
 * referencia, con la placa plateada) a la izquierda y, a la derecha, la tapa del álbum que
 * suena, el título y la lista de pistas. La tapa también va en la etiqueta del vinilo.
 */
@Composable
private fun TvTurntable(vm: MainViewModel, album: Album, ps: PlayerState, onBack: () -> Unit) {
    val index = ps.index.coerceIn(0, album.songs.lastIndex)
    val song = album.songs[index]
    val art = rememberAlbumArt(album.coverSong, 512)
    val silver = ImageBitmap.imageResource(R.drawable.tex_silver)
    val chrome: Brush = remember(silver) { ShaderBrush(ImageShader(silver, TileMode.Mirror, TileMode.Mirror)) }
    val armImg = ImageBitmap.imageResource(R.drawable.tonearm)
    val metal = rememberTexture(R.drawable.tex_metal)
    val wood = rememberTexture(R.drawable.tex_wood_table)
    val tint = remember(album.id) { vinylTint(album.id) }
    val recMap = remember(album) { RecordMap(album.songs) }
    val seps = remember(recMap) { recMap.separators() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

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

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(wood)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { handleTurntableKey(vm, it) }
    ) {
        // sombra suave alrededor para dar profundidad a la mesa
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color(0x77000000))))
        )

        val aspect = 1.26f                                  // proporción del tornamesa de referencia
        val plateW = minOf((maxHeight - 40.dp) * aspect, maxWidth * 0.70f)
        val plateH = plateW / aspect
        val panelW = maxWidth - 40.dp - plateW - 24.dp
        val coverSize = minOf(panelW * 0.92f, maxHeight * 0.40f)

        // dirección del brazo (en las mismas proporciones que se dibuja)
        val wv = plateW.value
        val hv = plateH.value
        val overall = if (ps.hasQueue) recMap.fractionOf(index, ps.progress) else null
        val dirTarget = armDirGeo(
            p = Offset(wv * 0.824f, hv * 0.19f), c = Offset(wv * 0.385f, hv * 0.51f),
            rv = wv * 0.325f, len = wv * 0.504f, progress = overall, restDeg = 97f,
        )
        val armAnim = remember { Animatable(dirTarget) }
        LaunchedEffect(dirTarget) { armAnim.animateTo(dirTarget, tween(600)) }

        Row(
            Modifier.fillMaxSize().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ================= Tornamesa completo =================
            Box(
                Modifier
                    .size(plateW, plateH)
                    .shadow(20.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // placa plateada (tu textura) + cepillado + brillo
                    drawImage(
                        image = silver,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                    drawRect(brush = metal, alpha = 0.22f)
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color(0x22FFFFFF), Color.Transparent, Color(0x40000000))
                        )
                    )
                    // borde (bisel)
                    drawRect(Color(0x66000000), style = Stroke(width = w * 0.006f))

                    // plato: aro de aluminio con dos filas de puntos estroboscópicos
                    val c = Offset(w * 0.385f, h * 0.51f)
                    val ringR = w * 0.357f
                    drawCircle(color = Color(0x66000000), radius = ringR * 1.05f, center = c + Offset(0f, h * 0.012f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFE6E6E6), Color(0xFF8A8A8A)), center = c, radius = ringR
                        ),
                        radius = ringR, center = c,
                    )
                    for (row in 0..1) {
                        val rr = ringR * (if (row == 0) 0.955f else 0.905f)
                        val n = if (row == 0) 220 else 200
                        for (i in 0 until n) {
                            val a = i * (2.0 * PI / n)
                            drawCircle(
                                color = Color(0xFF1E1E1E), radius = w * 0.0032f,
                                center = Offset(c.x + rr * cos(a).toFloat(), c.y + rr * sin(a).toFloat()),
                            )
                        }
                    }
                    drawCircle(color = Color(0xFF161616), radius = ringR * 0.865f, center = c)

                    // perilla de encendido (arriba a la izquierda)
                    fun knob(cx: Float, cy: Float, r: Float) {
                        val kc = Offset(cx, cy)
                        drawCircle(color = Color(0x66000000), radius = r * 1.1f, center = kc + Offset(2f, 3f))
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0xFFEDEDED), Color(0xFF8E8E8E), Color(0xFFF7F7F7),
                                    Color(0xFF7C7C7C), Color(0xFFEDEDED),
                                ),
                                center = kc,
                            ),
                            radius = r, center = kc,
                        )
                        drawCircle(color = Color(0xFF3A3A3A), radius = r, center = kc, style = Stroke(width = 2f))
                    }
                    knob(w * 0.075f, h * 0.095f, w * 0.04f)

                    // base del brazo (motor)
                    val base = Offset(w * 0.824f, h * 0.19f)
                    drawCircle(color = Color(0x66000000), radius = w * 0.14f, center = base + Offset(4f, 6f))
                    drawCircle(color = Color(0xFF151515), radius = w * 0.135f, center = base)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF3A3A3A), Color(0xFF0E0E0E)), center = base, radius = w * 0.115f
                        ),
                        radius = w * 0.115f, center = base,
                    )
                    drawCircle(color = Color(0xFF080808), radius = w * 0.075f, center = base)

                    // fader de tempo (derecha) con su escala
                    val sx = w * 0.915f
                    drawRoundRect(
                        color = Color(0xFF151515),
                        topLeft = Offset(sx - w * 0.028f, h * 0.55f), size = Size(w * 0.056f, h * 0.37f),
                        cornerRadius = CornerRadius(10f),
                    )
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(sx - 2.5f, h * 0.575f), size = Size(5f, h * 0.32f),
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFF2F2F2), Color(0xFF8E8E8E), Color(0xFFE6E6E6)),
                            startY = h * 0.70f, endY = h * 0.75f,
                        ),
                        topLeft = Offset(sx - w * 0.024f, h * 0.70f), size = Size(w * 0.048f, h * 0.05f),
                        cornerRadius = CornerRadius(4f),
                    )
                    for (i in 0..8) {
                        val y = h * (0.575f + i * 0.04f)
                        drawLine(
                            color = Color(0xFF444444),
                            start = Offset(sx + w * 0.034f, y), end = Offset(sx + w * 0.05f, y),
                            strokeWidth = 2f,
                        )
                    }

                    // botones 33 / 45 (abajo a la izquierda)
                    drawRoundRect(
                        color = Color(0xFF1E3A6B),
                        topLeft = Offset(w * 0.115f, h * 0.905f), size = Size(w * 0.045f, h * 0.03f),
                        cornerRadius = CornerRadius(4f),
                    )
                    drawRoundRect(
                        color = Color(0xFF3A3A3A),
                        topLeft = Offset(w * 0.17f, h * 0.905f), size = Size(w * 0.045f, h * 0.03f),
                        cornerRadius = CornerRadius(4f),
                    )
                }

                // Vinilo (gira) con la tapa del álbum en la etiqueta
                Vinyl(
                    size = plateW * 0.65f,
                    color = tint,
                    rotation = rotation.value,
                    separators = seps,
                    labelArt = art,
                    modifier = Modifier.offset(
                        x = plateW * 0.385f - plateW * 0.325f,
                        y = plateH * 0.51f - plateW * 0.325f,
                    ),
                )

                // Brazo cromado
                Canvas(Modifier.fillMaxSize().zIndex(10f)) {
                    val w = size.width
                    val h = size.height
                    drawTonearmImage(armImg, Offset(w * 0.824f, h * 0.19f), w * 0.504f, armAnim.value)
                }

                // Botón START/STOP (abajo a la izquierda) = reproducir / pausar
                val br = plateW * 0.043f
                Box(
                    Modifier
                        .offset(x = plateW * 0.065f - br, y = plateH * 0.88f - br)
                        .size(br * 2)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(Color(0xFFEDEDED), Color(0xFF8E8E8E), Color(0xFFF7F7F7), Color(0xFF7C7C7C), Color(0xFFEDEDED))
                            )
                        )
                        .border(3.dp, if (ps.isPlaying) LedGreen else Color(0xFF3A7BD5), CircleShape)
                        .clickable { vm.player.toggle() }
                )
                Text(
                    "START/STOP",
                    color = Color(0xFF2A2A2A), fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.offset(x = plateW * 0.065f - 28.dp, y = plateH * 0.88f + br + 2.dp),
                )
            }

            Spacer(Modifier.width(24.dp))

            // ================= Panel: tapa del álbum + pistas =================
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xB3120C08))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(coverSize)
                        .shadow(14.dp, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .background(albumColor(album.id))
                ) {
                    if (art != null) {
                        Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    album.title, color = Color(0xFFE8E0D0), fontSize = 20.sp,
                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    album.artist, color = Color(0xFFBBAA99), fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                LcdDisplay(text = "${index + 1}. ${song.title}", modifier = Modifier.fillMaxWidth())
                ps.audioInfo?.let {
                    Text(
                        it, color = LcdGreen.copy(alpha = 0.85f), fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))

                // pista anterior / mezclar / siguiente
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton("⏮", size = 46.dp) { vm.player.previous() }
                    RoundButton("⇄", active = ps.shuffle, size = 46.dp) { vm.player.toggleShuffle() }
                    RoundButton("⏭", size = 46.dp) { vm.player.next() }
                    RoundButton("‹", size = 46.dp, onClick = onBack)
                }
                Spacer(Modifier.height(10.dp))

                // lista de pistas con la actual resaltada
                val listState = rememberLazyListState()
                LaunchedEffect(index) {
                    if (album.songs.isNotEmpty()) listState.animateScrollToItem(index)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                    itemsIndexed(album.songs) { i, sg ->
                        Text(
                            "${i + 1}. ${sg.title}",
                            color = if (i == index) LcdGreen else Color(0xFFCCC0B0),
                            fontWeight = if (i == index) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.selectTrack(i) }
                                .padding(vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}
