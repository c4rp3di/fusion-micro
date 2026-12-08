package com.example.escucha

data class Utterance(val speaker: Int, val text: String, val start: Double, val end: Double)

data class SpeakerStat(val id: Int, val name: String, val words: Int, val seconds: Double,
                       val turns: Int, val wpm: Double, val share: Double)

fun mmss(sec: Double): String {
    val s = sec.toInt()
    return "%02d:%02d".format(s / 60, s % 60)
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
