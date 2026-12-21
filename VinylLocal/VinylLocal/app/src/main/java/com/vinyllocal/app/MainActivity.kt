package com.vinyllocal.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vinyllocal.app.cast.CastSupport
import com.vinyllocal.app.ui.screens.AlbumDetailScreen
import com.vinyllocal.app.ui.screens.CrateScreen
import com.vinyllocal.app.ui.screens.EntranceScreen
import com.vinyllocal.app.ui.screens.SettingsScreen
import com.vinyllocal.app.ui.screens.TurntableScreen
import com.vinyllocal.app.ui.theme.VinylTheme
import com.vinyllocal.app.ui.theme.WoodBrush

enum class Screen { Crate, Turntable, Settings, Detail }

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CastSupport.init(this)
        setContent { VinylTheme { App() } }
    }
}

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, audioPerm) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> granted = result[audioPerm] == true }

    LaunchedEffect(granted) { if (granted) vm.load() }

    // Aviso cuando un archivo no se puede reproducir y se salta a la siguiente pista
    val playerState by vm.player.state.collectAsState()
    LaunchedEffect(playerState.skipped) {
        if (playerState.skipped > 0) {
            Toast.makeText(ctx, "No se pudo reproducir esa pista", Toast.LENGTH_SHORT).show()
        }
    }

    var screen by rememberSaveable { mutableStateOf(Screen.Crate) }
    BackHandler(enabled = screen != Screen.Crate) { screen = Screen.Crate }

    val detail = vm.detailAlbum
    var entered by rememberSaveable { mutableStateOf(!vm.showDoor) }

    when {
        !entered -> EntranceScreen { entered = true }

        !granted -> CenterMessage(
            "Necesito acceso a tu música para armar tu colección.",
            buttonLabel = "Dar permiso",
        ) {
            val perms = buildList {
                add(audioPerm)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            launcher.launch(perms.toTypedArray())
        }

        vm.loading && vm.albums.isEmpty() -> CenterMessage("Buscando tu música…")

        screen == Screen.Settings -> SettingsScreen(vm) { screen = Screen.Crate }

        vm.albums.isEmpty() -> CenterMessage(
            "No encontré canciones en el almacenamiento interno ni en la tarjeta SD.",
            buttonLabel = "Volver a escanear",
            secondLabel = "Elegir carpeta de música",
            onSecond = { screen = Screen.Settings },
        ) { vm.load(); vm.rescan() }

        screen == Screen.Detail && detail != null -> AlbumDetailScreen(
            vm, detail,
            onBack = { screen = Screen.Crate },
            onOpenTurntable = { screen = Screen.Turntable },
        )

        screen == Screen.Crate || screen == Screen.Detail -> CrateScreen(
            vm,
            onOpenTurntable = { screen = Screen.Turntable },
            onOpenSettings = { screen = Screen.Settings },
            onOpenDetail = { vm.openDetail(it); screen = Screen.Detail },
        )
        else -> TurntableScreen(
            vm,
            onOpenDetail = { vm.selectedAlbum?.let { vm.openDetail(it); screen = Screen.Detail } },
        ) { screen = Screen.Crate }
    }
}

@Composable
private fun CenterMessage(
    text: String,
    buttonLabel: String? = null,
    secondLabel: String? = null,
    onSecond: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().background(WoodBrush).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = Color.White, textAlign = TextAlign.Center)
        if (buttonLabel != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onClick) { Text(buttonLabel) }
        }
        if (secondLabel != null) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = onSecond) { Text(secondLabel) }
        }
    }
}
