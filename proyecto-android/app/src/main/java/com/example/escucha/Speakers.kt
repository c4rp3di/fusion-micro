package com.example.escucha

import kotlin.math.sqrt

data class Utterance(val speaker: Int, val text: String, val start: Double, val end: Double)

data class SpeakerStat(val id: Int, val name: String, val words: Int, val seconds: Double,
                       val turns: Int, val wpm: Double, val share: Double)

fun mmss(sec: Double): String {
    val s = sec.toInt()
    return "%02d:%02d".format(s / 60, s % 60)
}

class SpeakerBank(var threshold: Float, var max: Int) {
    private val cents = ArrayList<DoubleArray>()
    private val counts = ArrayList<Int>()

    private fun norm(a: DoubleArray): DoubleArray {
        var n = 0.0; for (v in a) n += v * v
        n = sqrt(n) + 1e-9
        return DoubleArray(a.size) { a[it] / n }
    }
    private fun dist(a: DoubleArray, b: DoubleArray): Double {
        var d = 0.0; for (i in a.indices) d += a[i] * b[i]
        return 1.0 - d
    }

    fun assign(v0: DoubleArray): Int {
        val v = norm(v0)
        if (cents.isEmpty()) { cents.add(v); counts.add(1); return 0 }
        var best = 0; var bd = Double.MAX_VALUE
        for (i in cents.indices) { val d = dist(v, cents[i]); if (d < bd) { bd = d; best = i } }
        if (bd > threshold && cents.size < max) { cents.add(v); counts.add(1); return cents.size - 1 }
        val n = counts[best]
        val cur = cents[best]
        for (i in cur.indices) cur[i] = (cur[i] * n + v[i]) / (n + 1)
        counts[best] = n + 1
        return best
    }
    fun reset() { cents.clear(); counts.clear() }
}

fun computeStats(list: List<Utterance>, names: Map<Int, String>): List<SpeakerStat> {
    val totalSec = list.sumOf { it.end - it.start }.coerceAtLeast(0.001)
    return list.groupBy { it.speaker }.map { (id, us) ->
        val words = us.sumOf { u -> u.text.split(" ").count { w -> w.isNotBlank() } }
        val sec = us.sumOf { it.end - it.start }
        var turns = 0; var prev = -1
        for (u in list) { if (u.speaker == id && prev != id) turns++; prev = u.speaker }
        SpeakerStat(id, names[id] ?: "Voz ${id + 1}", words, sec, turns,
            if (sec > 0) words / (sec / 60.0) else 0.0, sec / totalSec)
    }.sortedBy { it.id }
}
