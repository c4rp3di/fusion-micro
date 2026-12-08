package com.example.escucha

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Catalog {
    private const val B = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
    val whisper = linkedMapOf(
        "small" to B + "asr-models/sherpa-onnx-whisper-small.tar.bz2",
        "medium" to B + "asr-models/sherpa-onnx-whisper-medium.tar.bz2",
        "turbo" to B + "asr-models/sherpa-onnx-whisper-turbo.tar.bz2"
    )
    const val SEG = B + "speaker-segmentation-models/sherpa-onnx-pyannote-segmentation-3-0.tar.bz2"
    const val EMB = B + "speaker-recongition-models/3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx"
}

class Settings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings2", Context.MODE_PRIVATE)
    var theme by mutableStateOf(sp.getString("theme", "system")!!)
    var accent by mutableStateOf(sp.getInt("accent", 0))
    var fontScale by mutableStateOf(sp.getFloat("fontScale", 1f))
    var compact by mutableStateOf(sp.getBoolean("compact", false))
    var keepScreenOn by mutableStateOf(sp.getBoolean("keepScreenOn", true))
    var autoProcess by mutableStateOf(sp.getBoolean("autoProcess", true))
    var whisperKey by mutableStateOf(sp.getString("whisperKey", "turbo")!!)
    var language by mutableStateOf(sp.getString("language", "es")!!)
    var threads by mutableStateOf(sp.getInt("threads", 6))
    var numSpeakers by mutableStateOf(sp.getInt("numSpeakers", 0))
    var threshold by mutableStateOf(sp.getFloat("threshold", 0.5f))
    var minSeg by mutableStateOf(sp.getFloat("minSeg", 0.4f))
    var mergeGap by mutableStateOf(sp.getFloat("mergeGap", 0.8f))
    var segUrl by mutableStateOf(sp.getString("segUrl", Catalog.SEG)!!)
    var embUrl by mutableStateOf(sp.getString("embUrl", Catalog.EMB)!!)

    val whisperUrl get() = Catalog.whisper[whisperKey] ?: Catalog.whisper["small"]!!

    fun save() = sp.edit()
        .putString("theme", theme).putInt("accent", accent).putFloat("fontScale", fontScale)
        .putBoolean("compact", compact).putBoolean("keepScreenOn", keepScreenOn)
        .putBoolean("autoProcess", autoProcess).putString("whisperKey", whisperKey)
        .putString("language", language).putInt("threads", threads).putInt("numSpeakers", numSpeakers)
        .putFloat("threshold", threshold).putFloat("minSeg", minSeg).putFloat("mergeGap", mergeGap)
        .putString("segUrl", segUrl).putString("embUrl", embUrl).apply()
}
