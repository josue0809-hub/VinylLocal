package com.vinyllocal.app.cast

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Mini servidor HTTP para Chromecast: el Chromecast no puede leer archivos del teléfono,
 * así que se los entrega por la red local (con soporte de "Range" para adelantar/retroceder).
 *   GET /audio/{id}  -> la canción original, sin convertir
 *   GET /art/{id}    -> la portada en JPEG
 */
class LocalMediaServer(private val context: Context) {

    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val uris = ConcurrentHashMap<String, Uri>()
    private val artCache = ConcurrentHashMap<String, ByteArray>()
    @Volatile private var port = 0

    fun register(id: String, uri: Uri) { uris[id] = uri }

    @Synchronized
    fun start() {
        if (serverSocket != null) return
        val ss = ServerSocket(0)
        serverSocket = ss
        port = ss.localPort
        Thread {
            while (!ss.isClosed) {
                try {
                    val s = ss.accept()
                    pool.execute { handle(s) }
                } catch (e: IOException) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "vinyl-cast-http"
            start()
        }
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    /** http://IP-del-teléfono:puerto, o null si no hay red Wi-Fi/local. */
    fun baseUrl(): String? {
        if (serverSocket == null) return null
        val ip = localIp() ?: return null
        return "http://$ip:$port"
    }

    fun mimeFor(uri: Uri): String {
        val t = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (t != null && t.startsWith("audio/")) {
            return when (t) {
                "audio/x-flac" -> "audio/flac"
                "audio/x-wav", "audio/wave" -> "audio/wav"
                else -> t
            }
        }
        val name = (uri.lastPathSegment ?: "").lowercase()
        return when {
            name.endsWith(".flac") -> "audio/flac"
            name.endsWith(".wav") -> "audio/wav"
            name.endsWith(".m4a") || name.endsWith(".aac") -> "audio/mp4"
            name.endsWith(".ogg") || name.endsWith(".opus") -> "audio/ogg"
            else -> "audio/mpeg"
        }
    }

    private fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()

    // ---------------- HTTP ----------------

    private fun handle(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 30_000
            val input = BufferedInputStream(s.getInputStream())
            val out = BufferedOutputStream(s.getOutputStream())
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore('?')
            var range: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
            }
            try {
                when {
                    path.startsWith("/audio/") -> serveAudio(out, method, Uri.decode(path.removePrefix("/audio/")), range)
                    path.startsWith("/art/") -> serveArt(out, method, Uri.decode(path.removePrefix("/art/")))
                    else -> notFound(out)
                }
                out.flush()
            } catch (_: IOException) {
                // el Chromecast cerró la conexión (p. ej. al saltar de pista): es normal
            }
        }
    }

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun writeHead(out: OutputStream, status: String, headers: Map<String, String>) {
        val sb = StringBuilder("HTTP/1.1 ").append(status).append("\r\n")
        headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("Access-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    private fun notFound(out: OutputStream) {
        writeHead(out, "404 Not Found", mapOf("Content-Length" to "0"))
    }

    private fun serveAudio(out: OutputStream, method: String, id: String, rangeHeader: String?) {
        val uri = uris[id] ?: return notFound(out)
        val cr = context.contentResolver
        val pfd = try { cr.openFileDescriptor(uri, "r") } catch (e: Exception) { null } ?: return notFound(out)

        pfd.use { p ->
            var total = p.statSize
            if (total < 0) {
                total = runCatching { cr.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L
            }
            val mime = mimeFor(uri)
            var start = 0L
            var end = if (total > 0) total - 1 else -1L
            var partial = false

            if (rangeHeader != null && total > 0 && rangeHeader.startsWith("bytes=")) {
                val spec = rangeHeader.removePrefix("bytes=").substringBefore(',')
                val a = spec.substringBefore('-')
                val b = spec.substringAfter('-', "")
                if (a.isEmpty()) {
                    val n = b.toLongOrNull() ?: 0L
                    start = (total - n).coerceAtLeast(0L)
                } else {
                    start = a.toLongOrNull() ?: 0L
                    if (b.isNotEmpty()) end = (b.toLongOrNull() ?: end).coerceAtMost(total - 1)
                }
                partial = true
            }
            if (total > 0 && start >= total) {
                writeHead(out, "416 Range Not Satisfiable", mapOf("Content-Range" to "bytes */$total", "Content-Length" to "0"))
                return
            }

            val length = if (total > 0) end - start + 1 else -1L
            val headers = LinkedHashMap<String, String>()
            headers["Content-Type"] = mime
            headers["Accept-Ranges"] = "bytes"
            if (length >= 0) headers["Content-Length"] = length.toString()
            if (partial) headers["Content-Range"] = "bytes $start-$end/$total"
            writeHead(out, if (partial) "206 Partial Content" else "200 OK", headers)
            if (method == "HEAD") return

            FileInputStream(p.fileDescriptor).use { fis ->
                val ch = fis.channel
                ch.position(start)
                val buf = ByteBuffer.allocate(64 * 1024)
                var remaining = if (length >= 0) length else Long.MAX_VALUE
                while (remaining > 0) {
                    buf.clear()
                    if (remaining < buf.capacity()) buf.limit(remaining.toInt())
                    val n = ch.read(buf)
                    if (n <= 0) break
                    out.write(buf.array(), 0, n)
                    remaining -= n
                }
            }
        }
    }

    private fun serveArt(out: OutputStream, method: String, id: String) {
        val bytes = artCache[id]
            ?: uris[id]?.let { artJpeg(it) }?.also { artCache[id] = it }
            ?: return notFound(out)
        writeHead(out, "200 OK", mapOf("Content-Type" to "image/jpeg", "Content-Length" to bytes.size.toString()))
        if (method != "HEAD") out.write(bytes)
    }

    private fun artJpeg(uri: Uri): ByteArray? {
        var bmp: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 29 && uri.authority == "media") {
            bmp = runCatching { context.contentResolver.loadThumbnail(uri, Size(512, 512), null) }.getOrNull()
        }
        if (bmp == null) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val pic = r.embeddedPicture
                if (pic != null) bmp = BitmapFactory.decodeByteArray(pic, 0, pic.size)
            } catch (e: Exception) {
                // sin portada
            } finally {
                r.release()
            }
        }
        val b = bmp ?: return null
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, 85, o)
        return o.toByteArray()
    }
}
