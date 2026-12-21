package com.vinyllocal.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.R
import com.vinyllocal.app.ui.theme.rememberTexture
import kotlinx.coroutines.launch

private val Cream = Color(0xFFE8E0D0)

/**
 * Puerta de entrada (dibujada por código): una tienda de discos con su letrero.
 * Desliza hacia arriba, toca la pantalla o pulsa OK en el control remoto para entrar.
 */
@Composable
fun EntranceScreen(onEnter: () -> Unit) {
    val woodDark = rememberTexture(R.drawable.tex_wood_dark)
    val woodTable = rememberTexture(R.drawable.tex_wood_table)
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }                 // 0 = cerrada, 1 = ya entró
    var entering by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp > cfg.screenHeightDp * 1.25f
    val pulse by rememberInfiniteTransition(label = "hint").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse",
    )

    fun enter() {
        if (entering) return
        entering = true
        scope.launch {
            rise.animateTo(1f, tween(500))
            onEnter()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(woodDark)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter ||
                        e.key == Key.DirectionUp || e.key == Key.DirectionDown)
                ) { enter(); true } else false
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { change, dy ->
                    change.consume()
                    drag += dy
                    if (drag < -120f) enter()
                }
            }
            .clickable { enter() }
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = -rise.value * size.height * 0.35f
                    alpha = 1f - rise.value
                }
        ) {
            val doorW = minOf(maxWidth * 0.64f, 300.dp, maxHeight * 0.36f)
            val doorH = doorW * 1.7f

            // viñeta
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent, Color(0xAA000000))))
            )
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Sign(woodTable)
                Door(doorW, doorH, woodTable)
                Text(
                    if (wide) "Pulsa OK para entrar" else "↑  Desliza para entrar",
                    color = Cream, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(pulse),
                )
            }
        }
    }
}

@Composable
private fun Sign(woodTable: Brush) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .clip(shape)
            .background(woodTable)
            .border(3.dp, Color(0xFF241408), shape)
    ) {
        Box(Modifier.matchParentSize().background(Color(0x66000000)))
        Column(
            Modifier.padding(horizontal = 26.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "VINYL LOCAL", color = Cream, fontSize = 30.sp, fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold, letterSpacing = 3.sp, textAlign = TextAlign.Center,
            )
            Text(
                "Tu música · Tu colección", color = Color(0xFFBBAA99), fontSize = 12.sp,
                letterSpacing = 1.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Door(w: Dp, h: Dp, woodTable: Brush) {
    Box(
        Modifier
            .size(w, h)
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .background(woodTable)
    ) {
        Box(Modifier.matchParentSize().background(Color(0x77000000)))
        Canvas(Modifier.matchParentSize()) {
            val cw = size.width
            val ch = size.height
            val m = cw * 0.09f
            val winTop = ch * 0.08f
            val winH = ch * 0.46f
            val winL = m
            val winR = cw - m

            // vidrio con luz cálida
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFF6CF7A), Color(0xFF8A5214)), startY = winTop, endY = winTop + winH
                ),
                topLeft = Offset(winL, winTop), size = Size(winR - winL, winH), cornerRadius = CornerRadius(8f),
            )
            // discos detrás del vidrio
            clipRect(left = winL, top = winTop, right = winR, bottom = winTop + winH) {
                for (cx in listOf(cw * 0.30f, cw * 0.68f)) {
                    val c = Offset(cx, winTop + winH * 0.70f)
                    drawCircle(color = Color(0xFF151515), radius = cw * 0.17f, center = c)
                    drawCircle(color = Color(0xFFD9B25A), radius = cw * 0.06f, center = c)
                    drawCircle(color = Color(0xFF151515), radius = cw * 0.012f, center = c)
                }
            }
            // reflejos del vidrio
            drawLine(Color(0x33FFFFFF), Offset(winL + cw * 0.1f, winTop), Offset(winL + cw * 0.35f, winTop + winH), 14f)
            drawLine(Color(0x22FFFFFF), Offset(winL + cw * 0.3f, winTop), Offset(winL + cw * 0.5f, winTop + winH), 8f)
            // travesaños y marco de la ventana
            drawLine(Color(0xFF2A1A0E), Offset((winL + winR) / 2, winTop), Offset((winL + winR) / 2, winTop + winH), 6f)
            drawLine(Color(0xFF2A1A0E), Offset(winL, winTop + winH / 2), Offset(winR, winTop + winH / 2), 6f)
            drawRoundRect(
                color = Color(0xFF2A1A0E), topLeft = Offset(winL, winTop), size = Size(winR - winL, winH),
                cornerRadius = CornerRadius(8f), style = Stroke(8f),
            )
            // paneles inferiores
            for ((top, hh) in listOf(0.62f to 0.12f, 0.78f to 0.15f)) {
                drawRoundRect(
                    color = Color(0x88000000), topLeft = Offset(m, ch * top), size = Size(cw - 2 * m, ch * hh),
                    cornerRadius = CornerRadius(6f), style = Stroke(4f),
                )
            }
            // pomo
            drawCircle(color = Color(0xFFD9B25A), radius = cw * 0.035f, center = Offset(cw - m * 0.9f, ch * 0.60f))
            drawCircle(color = Color(0x88FFFFFF), radius = cw * 0.012f, center = Offset(cw - m * 0.9f - 3f, ch * 0.60f - 3f))
        }
        Text(
            "ABIERTO", color = Color(0xFF3A1F0A), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = h * 0.30f)
                .background(Cream)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
