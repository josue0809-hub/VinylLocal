# Vinyl Local

Reproductor estilo "caja de discos + tocadiscos" que usa SOLO tu música local
(almacenamiento interno, tarjeta SD y carpetas que elijas). Kotlin + Jetpack Compose + Media3 + Room.

## Obtener el APK (sin instalar nada en la PC)
1. Crea un repositorio en github.com y sube todo este proyecto (rama `main`).
2. Pestaña **Actions** > "Build APK" > espera ~5 min.
3. Descarga el artefacto **VinylLocal-apk** (zip con `VinylLocal.apk`).
   Alternativa: crea una *Release* con etiqueta `v0.2.0` y el APK aparece como descarga directa.
4. En el celular: abre el APK > permite "instalar apps desconocidas" > Instalar.

## O compilar con Android Studio
File > Open > carpeta `VinylLocal` > Run (teléfono con Android 10+).

## Estructura
- `data/MusicScanner.kt`    MediaStore (interno + SD)
- `data/SafScanner.kt`      carpetas elegidas con el selector del sistema
- `data/db/AppDatabase.kt`  caché Room (arranque instantáneo)
- `MainViewModel.kt`        caché + reescaneo automático (ContentObserver)
- `player/`                 ExoPlayer + MediaSession (segundo plano)
- `ui/screens/`             Caja, Tocadiscos, Ajustes
