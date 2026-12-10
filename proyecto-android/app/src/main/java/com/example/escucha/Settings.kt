package com.example.escucha

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Catalog {
    private const val REL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
    // Modelos streaming espanol (pequenos, en vivo). Cambiables en Ajustes.
    val live = linkedMapOf(
        "es-kroko" to REL + "asr-models/sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06.tar.bz2",
        "es-rioplatense" to REL + "asr-models/sherpa-onnx-streaming-zipformer-es-2023-02-20.tar.bz2"
    )
    const val EMB = REL + "speaker-recongition-models/3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx"
}

class Settings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings3", Context.MODE_PRIVATE)
    var theme by mutableStateOf(sp.getString("theme", "system")!!)
    var accent by mutableStateOf(sp.getInt("accent", 0))
    var fontScale by mutableStateOf(sp.getFloat("fontScale", 1f))
    var compact by mutableStateOf(sp.getBoolean("compact", false))
    var keepScreenOn by mutableStateOf(sp.getBoolean("keepScreenOn", true))
    var showPartial by mutableStateOf(sp.getBoolean("showPartial", true))
    var autoSave by mutableStateOf(sp.getBoolean("autoSave", true))
    var modelKey by mutableStateOf(sp.getString("modelKey", "es-kroko")!!)
    var threshold by mutableStateOf(sp.getFloat("threshold", 0.55f))
    var maxSpeakers by mutableStateOf(sp.getInt("maxSpeakers", 6))
    var minWords by mutableStateOf(sp.getInt("minWords", 3))
    var threads by mutableStateOf(sp.getInt("threads", 4))
    var rule1 by mutableStateOf(sp.getFloat("rule1", 2.4f))
    var rule2 by mutableStateOf(sp.getFloat("rule2", 1.2f))
    var modelUrl by mutableStateOf(sp.getString("modelUrl", live["es-kroko"]!!)!!)
    var embUrl by mutableStateOf(sp.getString("embUrl", Catalog.EMB)!!)

    fun save() = sp.edit()
        .putString("theme", theme).putInt("accent", accent).putFloat("fontScale", fontScale)
        .putBoolean("compact", compact).putBoolean("keepScreenOn", keepScreenOn)
        .putBoolean("showPartial", showPartial).putBoolean("autoSave", autoSave)
        .putString("modelKey", modelKey).putFloat("threshold", threshold).putInt("maxSpeakers", maxSpeakers)
        .putInt("minWords", minWords).putInt("threads", threads)
        .putFloat("rule1", rule1).putFloat("rule2", rule2)
        .putString("modelUrl", modelUrl).putString("embUrl", embUrl).apply()
}
