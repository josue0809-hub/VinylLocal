package com.vinyllocal.app.ui.components

import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.vinyllocal.app.R
import com.vinyllocal.app.cast.CastSupport

/** Botón de Chromecast (solo aparece si el dispositivo lo soporta). */
@Composable
fun CastButton(modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val ready by CastSupport.ready.collectAsState()
    if (!ready) return
    val ctx = LocalContext.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A3A3A), Color(0xFF141414))))
            .border(1.dp, Color(0x33FFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { c ->
                val themed = ContextThemeWrapper(c, R.style.CastButtonTheme)
                MediaRouteButton(themed).also { btn ->
                    runCatching { CastButtonFactory.setUpMediaRouteButton(ctx, btn) }
                }
            },
            modifier = Modifier.size(size * 0.62f),
        )
    }
}
