package com.vinyllocal.app.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.R
import com.vinyllocal.app.ui.theme.LcdGreen
import kotlin.math.roundToInt

/** Pantallita LCD con texto verde brillante (resplandor). */
@Composable
fun LcdDisplay(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF040704), Color(0xFF0E150E))))
            .border(2.dp, Color(0xFF2B2B2B), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text,
            color = LcdGreen,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                shadow = Shadow(
                    color = LcdGreen.copy(alpha = 0.85f),
                    offset = Offset.Zero,
                    blurRadius = 14f,
                )
            ),
        )
    }
}

/** Botón redondo oscuro (estilo de la app original). */
@Composable
fun RoundButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color = Color.White,
    size: Dp = 46.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A3A3A), Color(0xFF141414))))
            .border(
                if (active) 2.dp else 1.dp,
                if (active) LcdGreen else Color(0x33FFFFFF),
                CircleShape,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = tint, fontSize = (size.value * 0.4f).sp)
    }
}

/** Botón redondo del panel del tocadiscos, con su LED encima. */
@Composable
fun PanelButton(label: String, ledOn: Boolean, ledColor: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (ledOn) ledColor else Color(0xFF2E2E2E))
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF454545), Color(0xFF121212))))
                .border(2.dp, Color(0xFF0A0A0A), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Color(0xFF9A9A9A), fontSize = 18.sp)
        }
    }
}

/** Color del vinilo, estable por álbum (tonos profundos y translúcidos). */
fun vinylTint(albumId: Long): Color =
    Color.hsv((((albumId % 360) + 360) % 360).toFloat(), 0.55f, 0.32f)

/**
 * Disco de vinilo con la fotografía real (surcos y reflejos), un tinte suave por álbum,
 * separadores de pista y la etiqueta crema con aro marrón encima.
 */
@Composable
fun Vinyl(
    size: Dp,
    color: Color,
    rotation: Float = 0f,
    separators: List<Float> = listOf(0.58f, 0.74f, 0.88f),
    labelArt: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val disc = ImageBitmap.imageResource(R.drawable.vinyl_disc)
    // versión viva del color del álbum (solo aporta el tono)
    val mx = maxOf(color.red, color.green, color.blue).coerceAtLeast(0.01f)
    val vivid = Color(color.red / mx, color.green / mx, color.blue / mx)

    Canvas(modifier.size(size).graphicsLayer { rotationZ = rotation }) {
        val r = this.size.minDimension / 2f
        val c = center
        val px = (r * 2f).roundToInt()

        // sombra (simétrica para que no "gire" con el disco)
        drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = r * 1.03f, center = c)
        // fotografía del vinilo
        drawImage(
            image = disc,
            dstSize = IntSize(px, px),
            filterQuality = FilterQuality.High,
        )
        // tinte suave: conserva los reflejos y da un matiz distinto a cada álbum
        drawCircle(
            color = vivid, radius = r * 0.975f, center = c,
            alpha = 0.30f, blendMode = BlendMode.Color,
        )
        // separadores de pista (fracciones del radio)
        for (b in separators) {
            drawCircle(
                color = Color.White.copy(alpha = 0.16f), radius = r * b, center = c,
                style = Stroke(width = 2f),
            )
        }
        // etiqueta: con la tapa del álbum (recortada en círculo) o aro marrón + centro crema
        val lr = r * 0.34f
        if (labelArt != null) {
            val sq = minOf(labelArt.width, labelArt.height)
            clipPath(Path().apply { addOval(Rect(center = c, radius = lr)) }) {
                drawImage(
                    image = labelArt,
                    srcOffset = IntOffset((labelArt.width - sq) / 2, (labelArt.height - sq) / 2),
                    srcSize = IntSize(sq, sq),
                    dstOffset = IntOffset((c.x - lr).roundToInt(), (c.y - lr).roundToInt()),
                    dstSize = IntSize((lr * 2f).roundToInt(), (lr * 2f).roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
            }
            drawCircle(
                color = Color(0xFF2A1E12), radius = lr, center = c,
                style = Stroke(width = r * 0.016f),
            )
        } else {
            drawCircle(color = Color(0xFF8A6A45), radius = r * 0.345f, center = c)
            drawCircle(
                color = Color(0xFF5E4528), radius = r * 0.345f, center = c,
                style = Stroke(width = r * 0.018f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFF6E7C4), Color(0xFFD9BF8C)), center = c, radius = r * 0.26f
                ),
                radius = r * 0.26f, center = c,
            )
        }
        drawCircle(color = Color(0xFF101010), radius = r * 0.032f, center = c)
    }
}
