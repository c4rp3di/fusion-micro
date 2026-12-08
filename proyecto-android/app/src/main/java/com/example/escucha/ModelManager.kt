package com.example.escucha

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object ModelManager {
    private fun isTar(url: String) = url.endsWith(".tar.bz2")

    fun pathFor(ctx: Context, url: String): File {
        val n = url.substringAfterLast('/')
        return File(ctx.filesDir, "models/" + if (isTar(url)) n.removeSuffix(".tar.bz2") else n)
    }

    fun isReady(ctx: Context, url: String): Boolean {
        val p = pathFor(ctx, url)
        return if (isTar(url)) File(p, ".ok").exists() else p.isFile && p.length() > 0
    }

    fun ensure(ctx: Context, url: String, onProgress: (Float) -> Unit): File {
        val target = pathFor(ctx, url)
        if (isReady(ctx, url)) return target
        target.deleteRecursively()
        target.parentFile?.mkdirs()
        val tmp = File(ctx.cacheDir, "dl.tmp")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000; c.readTimeout = 60000
        val total = c.contentLengthLong
        c.inputStream.use { i -> tmp.outputStream().use { o ->
            val b = ByteArray(64 * 1024); var done = 0L
            while (true) {
                val n = i.read(b); if (n < 0) break
                o.write(b, 0, n); done += n
                if (total > 0) onProgress(done.toFloat() / total * 0.85f)
            }
        } }
        if (!isTar(url)) { tmp.copyTo(target, overwrite = true); tmp.delete(); onProgress(1f); return target }
        target.mkdirs()
        val root = target.canonicalPath
        TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(tmp.inputStream()))).use { t ->
            while (true) {
                val e = t.nextEntry ?: break
                val rel = e.name.substringAfter('/', "")
                if (rel.isEmpty()) continue
                val f = File(target, rel)
                require(f.canonicalPath.startsWith(root)) { "archivo inseguro" }
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { o -> t.copyTo(o) } }
            }
        }
        tmp.delete(); File(target, ".ok").writeText("ok"); onProgress(1f)
        return target
    }
}
