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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.ui.theme.*

/** Pantallita LCD verde (título de la canción). */
@Composable
fun LcdDisplay(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(LcdBg)
            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = LcdGreen,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Botón redondo translúcido. */
@Composable
fun RoundButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 18.sp)
    }
}

/** Botón de panel metálico con LED (como pausa/play del video). */
@Composable
fun DeckButton(label: String, ledOn: Boolean, ledColor: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (ledOn) ledColor else Color(0xFF333333))
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(width = 56.dp, height = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MetalBrush)
                .border(1.dp, Color(0xFF555555), RoundedCornerShape(12.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Color(0xFF222222), fontSize = 16.sp)
        }
    }
}

/** Disco de vinilo: surcos, etiqueta central con la portada y agujero. */
@Composable
fun Vinyl(
    size: Dp,
    color: Color,
    art: ImageBitmap?,
    rotation: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size).rotate(rotation), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(color)
            // surcos
            var rad = r * 0.42f
            while (rad < r * 0.97f) {
                drawCircle(
                    Color.Black.copy(alpha = 0.22f), radius = rad, style = Stroke(width = 1.2f)
                )
                rad += r * 0.035f
            }
            // brillo (reflejos de luz en el vinilo)
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.13f),
                        Color.Transparent,
                        Color.Transparent,
                        Color.White.copy(alpha = 0.13f),
                        Color.Transparent,
                        Color.Transparent,
                    )
                )
            )
        }
        Box(
            Modifier
                .fillMaxSize(0.36f)
                .clip(CircleShape)
                .background(Color(0xFFC49A5A))
        ) {
            if (art != null) {
                Image(
                    art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
            }
        }
        Box(Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
    }
}

/** Brazo del tocadiscos. progress 0..1 mueve la aguja hacia el centro del disco. */
@Composable
fun Tonearm(angleDeg: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val pivot = Offset(size.width * 0.72f, size.height * 0.12f)
        val len = size.height * 0.78f
        // base
        drawCircle(Color(0xFF1C1C1C), radius = size.width * 0.20f, center = pivot)
        drawCircle(Color(0xFF3A3A3A), radius = size.width * 0.12f, center = pivot)
        rotateScope(angleDeg, pivot) {
            // brazo
            drawLine(
                Color(0xFFE6E6E6), pivot, Offset(pivot.x, pivot.y + len),
                strokeWidth = size.width * 0.045f
            )
            // cabezal
            drawRect(
                Color(0xFFBEBEBE),
                topLeft = Offset(pivot.x - size.width * 0.05f, pivot.y + len - 6f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.10f, size.height * 0.10f)
            )
            // contrapeso
            drawCircle(
                Color(0xFF2A2A2A), radius = size.width * 0.07f,
                center = Offset(pivot.x, pivot.y - size.width * 0.14f)
            )
        }
    }
}
