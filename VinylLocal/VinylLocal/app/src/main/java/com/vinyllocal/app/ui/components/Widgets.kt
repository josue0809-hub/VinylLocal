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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.ui.theme.LcdGreen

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
 * Disco de vinilo: cuerpo con degradado, surcos, separadores de pista,
 * reflejos de luz y etiqueta crema con aro marrón.
 */
@Composable
fun Vinyl(
    size: Dp,
    color: Color,
    rotation: Float = 0f,
    separators: List<Float> = listOf(0.58f, 0.74f, 0.88f),
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size).graphicsLayer { rotationZ = rotation }) {
        val r = this.size.minDimension / 2f
        val c = center
        val dark = lerp(color, Color.Black, 0.55f)

        // sombra (simétrica para que no "gire" con el disco)
        drawCircle(color = Color.Black.copy(alpha = 0.30f), radius = r * 1.03f, center = c)
        // cuerpo
        drawCircle(
            brush = Brush.radialGradient(listOf(color, dark), center = c, radius = r),
            radius = r, center = c,
        )
        // surcos finos
        var g = r * 0.40f
        while (g < r * 0.97f) {
            drawCircle(
                color = Color.Black.copy(alpha = 0.20f), radius = g, center = c,
                style = Stroke(width = 1.1f),
            )
            g += r * 0.03f
        }
        // separadores de pista (fracciones del radio)
        for (b in separators) {
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f), radius = r * b, center = c,
                style = Stroke(width = 3f),
            )
        }
        // reflejos de luz
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent,
                    Color.Transparent,
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent,
                    Color.Transparent,
                ),
                center = c,
            ),
            radius = r, center = c,
        )
        // etiqueta: aro marrón + centro crema
        drawCircle(color = Color(0xFF8A6A45), radius = r * 0.36f, center = c)
        drawCircle(
            color = Color(0xFF5E4528), radius = r * 0.36f, center = c,
            style = Stroke(width = r * 0.018f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFF6E7C4), Color(0xFFD9BF8C)), center = c, radius = r * 0.27f
            ),
            radius = r * 0.27f, center = c,
        )
        drawCircle(color = Color(0xFF101010), radius = r * 0.035f, center = c)
    }
}
