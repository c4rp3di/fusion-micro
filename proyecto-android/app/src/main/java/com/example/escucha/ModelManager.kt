package com.example.escucha

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object ModelManager {
    fun dirFor(ctx: Context, url: String): File =
        File(ctx.filesDir, "models/" + url.substringAfterLast('/').removeSuffix(".zip"))

    fun isReady(ctx: Context, url: String) = File(dirFor(ctx, url), ".ok").exists()

    /** Descarga y descomprime una sola vez. Despues todo funciona sin internet. */
    fun ensure(ctx: Context, url: String, onProgress: (Float) -> Unit): File {
        val target = dirFor(ctx, url)
        if (File(target, ".ok").exists()) return target
        target.deleteRecursively(); target.mkdirs()
        val tmp = File(ctx.cacheDir, "dl.zip")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        val total = c.contentLengthLong
        c.inputStream.use { i -> tmp.outputStream().use { o ->
            val b = ByteArray(32 * 1024); var done = 0L
            while (true) { val n = i.read(b); if (n < 0) break
                o.write(b, 0, n); done += n
                if (total > 0) onProgress(done.toFloat() / total * 0.9f) }
        } }
        val root = target.canonicalPath
        ZipInputStream(tmp.inputStream()).use { z ->
            var e = z.nextEntry
            while (e != null) {
                // quitamos la carpeta raiz del zip
                val rel = e.name.substringAfter('/', "")
                if (rel.isNotEmpty()) {
                    val f = File(target, rel)
                    require(f.canonicalPath.startsWith(root)) { "zip inseguro" }
                    if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                }
                e = z.nextEntry
            }
        }
        tmp.delete(); File(target, ".ok").writeText("ok"); onProgress(1f)
        return target
    }
}
