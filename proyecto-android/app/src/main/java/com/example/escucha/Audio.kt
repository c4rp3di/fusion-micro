package com.example.escucha

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Wav {
    const val RATE = 16000

    fun header(dataLen: Int): ByteArray {
        val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt(36 + dataLen); b.put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(1)
        b.putInt(RATE); b.putInt(RATE * 2); b.putShort(2); b.putShort(16)
        b.put("data".toByteArray()); b.putInt(dataLen)
        return b.array()
    }

    fun patch(f: File) {
        RandomAccessFile(f, "rw").use { r -> r.seek(0); r.write(header((f.length() - 44).toInt())) }
    }

    fun read(f: File): FloatArray {
        val bytes = f.readBytes()
        val n = (bytes.size - 44) / 2
        val bb = ByteBuffer.wrap(bytes, 44, n * 2).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(n)
        for (i in 0 until n) out[i] = bb.short / 32768f
        return out
    }
}
