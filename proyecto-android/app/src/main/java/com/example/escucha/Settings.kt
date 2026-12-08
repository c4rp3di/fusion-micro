package com.example.escucha

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Settings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var theme by mutableStateOf(sp.getString("theme", "system")!!)            // system|light|dark
    var accent by mutableStateOf(sp.getInt("accent", 0))                      // indice de paleta
    var fontScale by mutableStateOf(sp.getFloat("fontScale", 1f))
    var threshold by mutableStateOf(sp.getFloat("threshold", 0.45f))          // distancia coseno para nueva voz
    var maxSpeakers by mutableStateOf(sp.getInt("maxSpeakers", 6))
    var minWords by mutableStateOf(sp.getInt("minWords", 3))                  // minimo de palabras para fiarse de la voz
    var showPartial by mutableStateOf(sp.getBoolean("showPartial", true))
    var keepScreenOn by mutableStateOf(sp.getBoolean("keepScreenOn", true))
    var autoSave by mutableStateOf(sp.getBoolean("autoSave", true))
    var showTimestamps by mutableStateOf(sp.getBoolean("showTs", true))
    var compact by mutableStateOf(sp.getBoolean("compact", false))
    var modelUrl by mutableStateOf(sp.getString("modelUrl", DEFAULT_MODEL)!!)
    var spkUrl by mutableStateOf(sp.getString("spkUrl", DEFAULT_SPK)!!)

    fun save() = sp.edit()
        .putString("theme", theme).putInt("accent", accent).putFloat("fontScale", fontScale)
        .putFloat("threshold", threshold).putInt("maxSpeakers", maxSpeakers).putInt("minWords", minWords)
        .putBoolean("showPartial", showPartial).putBoolean("keepScreenOn", keepScreenOn)
        .putBoolean("autoSave", autoSave).putBoolean("showTs", showTimestamps).putBoolean("compact", compact)
        .putString("modelUrl", modelUrl).putString("spkUrl", spkUrl).apply()

    companion object {
        // Modelos pequenos y gratuitos de Vosk. Cambialos en Ajustes (p.ej. otro idioma).
        const val DEFAULT_MODEL = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
        const val DEFAULT_SPK = "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip"
    }
}
