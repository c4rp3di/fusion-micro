package com.example.escucha

import kotlin.math.sqrt

data class Utterance(val speaker: Int, val text: String, val start: Double, val end: Double, val wallMs: Long)

class SpeakerBank(var threshold: Float, var max: Int) {
    private val cents = ArrayList<DoubleArray>()
    private val counts = ArrayList<Int>()
    val size get() = cents.size

    private fun dist(a: DoubleArray, b: DoubleArray): Double {
        var d = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return 1.0 - d / (sqrt(na) * sqrt(nb) + 1e-9)
    }

    /** Devuelve el indice de la voz (0..n). Crea una nueva si es suficientemente distinta. */
    fun assign(v: DoubleArray): Int {
        if (cents.isEmpty()) { cents.add(v.copyOf()); counts.add(1); return 0 }
        var best = 0; var bd = Double.MAX_VALUE
        for (i in cents.indices) { val d = dist(v, cents[i]); if (d < bd) { bd = d; best = i } }
        if (bd > threshold && cents.size < max) { cents.add(v.copyOf()); counts.add(1); return cents.size - 1 }
        val n = counts[best]
        for (i in v.indices) cents[best][i] = (cents[best][i] * n + v[i]) / (n + 1)
        counts[best] = n + 1
        return best
    }
    fun reset() { cents.clear(); counts.clear() }
}

data class SpeakerStat(val id: Int, val name: String, val words: Int, val seconds: Double,
                       val turns: Int, val wpm: Double, val share: Double)

fun computeStats(list: List<Utterance>, names: Map<Int, String>): List<SpeakerStat> {
    val totalSec = list.sumOf { it.end - it.start }.coerceAtLeast(0.001)
    return list.groupBy { it.speaker }.map { (id, us) ->
        val words = us.sumOf { it.text.split(" ").count { w -> w.isNotBlank() } }
        val sec = us.sumOf { it.end - it.start }
        var turns = 0; var prev = -1
        for (u in list) { if (u.speaker == id && prev != id) turns++; prev = u.speaker }
        SpeakerStat(id, names[id] ?: "Voz ${id + 1}", words, sec, turns,
            if (sec > 0) words / (sec / 60.0) else 0.0, sec / totalSec)
    }.sortedBy { it.id }
}
