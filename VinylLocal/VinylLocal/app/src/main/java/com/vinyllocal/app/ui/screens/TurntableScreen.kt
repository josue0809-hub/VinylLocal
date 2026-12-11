package com.vinyllocal.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.R
import com.vinyllocal.app.data.Song
import com.vinyllocal.app.ui.components.*
import com.vinyllocal.app.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

// Geometría del tocadiscos (proporciones del ancho/alto de la placa metálica)
private const val PIVOT_X = 0.80f
private const val PIVOT_Y = 0.17f
private const val DISC_X = 0.07f
private const val DISC_Y = 0.47f
private const val DISC_R = 0.51f
private const val ARM_LEN = 0.65f
private const val ARM_REST_DIR = 95f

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
        if (songs.size in 2..40) (1 until songs.size).map { 0.93f - 0.50f * starts[it] }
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
    val r = rv * (0.93f - 0.50f * progress)
    val dx = cx - px; val dy = cy - py
    val d = sqrt(dx * dx + dy * dy)
    val alpha = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    val cosPhi = ((len * len + d * d - r * r) / (2f * len * d)).coerceIn(-1f, 1f)
    val phi = Math.toDegrees(acos(cosPhi).toDouble()).toFloat()
    return alpha - phi
}

/** Pantalla 2: tocadiscos (arriba, metal) + mesa de madera con los discos (abajo). */
@Composable
fun TurntableScreen(vm: MainViewModel, onBack: () -> Unit) {
    val album = vm.selectedAlbum ?: return
    val ps by vm.player.state.collectAsState()
    val index = ps.index.coerceIn(0, album.songs.lastIndex)
    val song = album.songs[index]
    val tint = remember(album.id) { vinylTint(album.id) }
    val metal = rememberTexture(R.drawable.tex_metal)
    val wood = rememberTexture(R.drawable.tex_wood_table)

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

    Column(Modifier.fillMaxSize().background(Color(0xFF1B1209))) {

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
                                    val frac = ((0.93f - r / rv) / 0.50f).coerceIn(0f, 1f)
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
                                        recMap.trackAt(((0.93f - r / rv) / 0.50f).coerceIn(0f, 1f)).first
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

                    // sombreado general de la placa
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x55000000))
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

                // Brazo cromado en S
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val p = Offset(w * PIVOT_X, h * PIVOT_Y)
                    val len = w * ARM_LEN

                    rotateScope(degrees = dir - 90f, pivot = p) {
                        // contrapeso
                        drawLine(
                            color = Color(0xFF262626),
                            start = p, end = Offset(p.x, p.y - w * 0.11f),
                            strokeWidth = w * 0.05f, cap = StrokeCap.Butt,
                        )
                        drawLine(
                            color = Color(0xFF6A6A6A),
                            start = Offset(p.x, p.y - w * 0.07f), end = Offset(p.x, p.y - w * 0.075f),
                            strokeWidth = w * 0.052f, cap = StrokeCap.Butt,
                        )

                        val arm = Path().apply {
                            moveTo(p.x, p.y)
                            cubicTo(
                                p.x + len * 0.10f, p.y + len * 0.35f,
                                p.x - len * 0.12f, p.y + len * 0.65f,
                                p.x, p.y + len,
                            )
                        }
                        translate(left = 6f, top = 8f) {
                            drawPath(arm, Color(0x55000000), style = Stroke(w * 0.03f, cap = StrokeCap.Round))
                        }
                        drawPath(arm, Color(0xFF5E5E5E), style = Stroke(w * 0.026f, cap = StrokeCap.Round))
                        drawPath(arm, Color(0xFFD6D6D6), style = Stroke(w * 0.017f, cap = StrokeCap.Round))
                        drawPath(arm, Color.White.copy(alpha = 0.9f), style = Stroke(w * 0.005f, cap = StrokeCap.Round))

                        // cabezal + cápsula
                        val hs = Offset(p.x - w * 0.022f, p.y + len - h * 0.012f)
                        drawRect(
                            color = Color(0xFFBEBEBE), topLeft = hs,
                            size = androidx.compose.ui.geometry.Size(w * 0.044f, h * 0.055f),
                        )
                        drawRect(
                            color = Color(0xFF2A2A2A),
                            topLeft = Offset(hs.x + w * 0.006f, hs.y + h * 0.03f),
                            size = androidx.compose.ui.geometry.Size(w * 0.032f, h * 0.022f),
                        )
                        // palanca de levantado
                        drawLine(
                            color = Color(0xFFCFCFCF),
                            start = Offset(p.x + w * 0.02f, p.y + len - h * 0.005f),
                            end = Offset(p.x + w * 0.05f, p.y + len + h * 0.04f),
                            strokeWidth = w * 0.008f, cap = StrokeCap.Round,
                        )
                    }
                    // eje del brazo
                    drawCircle(color = Color(0xFFCCCCCC), radius = w * 0.035f, center = p)
                    drawCircle(color = Color(0xFF555555), radius = w * 0.015f, center = p)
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

                // Volver
                RoundButton(
                    "‹",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp),
                    size = 44.dp,
                    onClick = onBack,
                )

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
                val screenW = LocalConfiguration.current.screenWidthDp.dp
                val pageSize = screenW * 0.84f
                val pager = rememberPagerState(initialPage = index) { album.songs.size }

                // El deslizamiento del usuario cambia la canción...
                LaunchedEffect(pager) {
                    snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
                        if (page != vm.player.state.value.index) vm.selectTrack(page)
                    }
                }
                // ...y los cambios de canción (siguiente, mezcla) mueven el pager.
                LaunchedEffect(ps.index) {
                    if (pager.currentPage != ps.index && ps.index in album.songs.indices) {
                        pager.animateScrollToPage(ps.index)
                    }
                }

                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(pageSize),
                    contentPadding = PaddingValues(horizontal = (screenW - pageSize) / 2),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Vinyl(
                        size = pageSize - 8.dp,
                        color = tint,
                        modifier = Modifier.padding(4.dp),
                    )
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
