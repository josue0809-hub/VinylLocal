package com.vinyllocal.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream

/** Portadas que el usuario eligió desde su galería (se guardan en el almacenamiento privado de la app). */
object CoverStore {

    /** Cambia cada vez que se guarda o quita una portada: las pantallas releen las imágenes. */
    var version by mutableStateOf(0)
        private set

    private fun dir(ctx: Context) = File(ctx.filesDir, "covers").apply { mkdirs() }
    private fun file(ctx: Context, albumId: Long) = File(dir(ctx), "$albumId.jpg")

    fun has(ctx: Context, albumId: Long): Boolean = file(ctx, albumId).exists()

    fun save(ctx: Context, albumId: Long, source: Uri): Boolean = try {
        val bmp = decode(ctx, source, 1200)
        if (bmp == null) false
        else {
            FileOutputStream(file(ctx, albumId)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            version++
            true
        }
    } catch (e: Exception) {
        false
    }

    fun remove(ctx: Context, albumId: Long) {
        file(ctx, albumId).delete()
        version++
    }

    fun load(ctx: Context, albumId: Long, maxSide: Int): Bitmap? {
        val f = file(ctx, albumId)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, bounds.outHeight, maxSide) }
        return BitmapFactory.decodeFile(f.path, opts)
    }

    private fun decode(ctx: Context, uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, bounds.outHeight, maxSide) }
        return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun sample(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        var m = maxOf(w, h)
        while (m / 2 >= maxSide) { s *= 2; m /= 2 }
        return s
    }
}
