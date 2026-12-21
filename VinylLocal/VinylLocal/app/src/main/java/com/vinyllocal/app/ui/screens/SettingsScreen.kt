package com.vinyllocal.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinyllocal.app.MainViewModel
import com.vinyllocal.app.ui.components.LcdDisplay
import com.vinyllocal.app.ui.components.RoundButton
import com.vinyllocal.app.ui.theme.WoodBrush

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.addFolder(uri) }

    Column(
        Modifier
            .fillMaxSize()
            .background(WoodBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("‹", onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text("Ajustes", color = Color.White, fontSize = 20.sp)
        }
        Spacer(Modifier.height(16.dp))

        LcdDisplay(
            text = "${vm.songCount} canciones · ${vm.albums.size} álbumes" +
                if (vm.scanning) " · escaneando…" else "",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Mostrar la puerta al iniciar", color = Color.White, fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = vm.showDoor, onCheckedChange = { vm.updateShowDoor(it) })
        }
        Spacer(Modifier.height(16.dp))

        Text("Orden de la colección", color = Color.White, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.sortMode == "artist") {
                Button(onClick = { vm.setSort("artist") }, modifier = Modifier.weight(1f)) { Text("Por artista") }
                OutlinedButton(onClick = { vm.setSort("album") }, modifier = Modifier.weight(1f)) { Text("Por álbum") }
            } else {
                OutlinedButton(onClick = { vm.setSort("artist") }, modifier = Modifier.weight(1f)) { Text("Por artista") }
                Button(onClick = { vm.setSort("album") }, modifier = Modifier.weight(1f)) { Text("Por álbum") }
            }
        }
        Spacer(Modifier.height(16.dp))

        Text("Carpetas adicionales", color = Color.White, fontSize = 16.sp)
        Text(
            "Tu música del teléfono y de la tarjeta SD se detecta sola. " +
                "Agrega aquí una carpeta si algo no aparece.",
            color = Color(0xFFBBAA99), fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(Modifier.weight(1f)) {
            items(vm.folders, key = { it }) { f ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Uri.decode(Uri.parse(f).lastPathSegment ?: f),
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    RoundButton("✕") { vm.removeFolder(f) }
                }
            }
        }

        Button(onClick = { picker.launch(null) }, modifier = Modifier.fillMaxWidth()) {
            Text("Añadir carpeta")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.rescan() }, modifier = Modifier.fillMaxWidth()) {
            Text("Reescanear ahora")
        }
    }
}
