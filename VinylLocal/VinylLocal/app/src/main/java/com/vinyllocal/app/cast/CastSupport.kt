package com.vinyllocal.app.cast

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/**
 * Chromecast solo se activa donde tiene sentido: dispositivos con Google Play Services
 * que NO son un televisor (el TV box ya es la pantalla). Si falta algo, no se muestra nada.
 */
object CastSupport {
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready

    fun isSupported(context: Context): Boolean {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return false
        return GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }

    fun init(context: Context) {
        val app = context.applicationContext
        if (!isSupported(app)) return
        runCatching {
            CastContext.getSharedInstance(app, Executors.newSingleThreadExecutor())
                .addOnSuccessListener { _ready.value = true }
                .addOnFailureListener { _ready.value = false }
        }
    }
}
