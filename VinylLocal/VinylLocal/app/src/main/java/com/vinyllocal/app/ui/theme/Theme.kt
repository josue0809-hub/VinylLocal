package com.vinyllocal.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val WoodDark = Color(0xFF1B1209)
val WoodMid = Color(0xFF3A2614)
val WoodLight = Color(0xFF5A3B1F)
val MetalLight = Color(0xFFC9C9C6)
val MetalDark = Color(0xFF8E8E8B)
val LcdGreen = Color(0xFF3CFF4A)
val LcdBg = Color(0xFF0A0F0A)
val LedRed = Color(0xFFFF3B30)
val LedGreen = Color(0xFF34C759)
val VinylBlack = Color(0xFF111111)

val WoodBrush = Brush.verticalGradient(listOf(WoodMid, WoodDark))
val MetalBrush = Brush.verticalGradient(listOf(MetalLight, MetalDark))

@Composable
fun VinylTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = LcdGreen,
            background = WoodDark,
            surface = WoodMid,
        ),
        content = content,
    )
}
