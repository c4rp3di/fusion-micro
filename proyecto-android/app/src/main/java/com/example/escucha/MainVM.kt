package com.example.escucha

import android.annotation.SuppressLint
import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class MainVM(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    var ready by mutableStateOf(checkReady())
    var progress by mutableStateOf(0f)
    var status by mutableStateOf("")
    var recording by mutableStateOf(false)
    var processing by mutableStateOf(false)
    var level by mutableStateOf(0f)
    var elapsed by mutableStateOf(0.0)
    var current by mutableStateOf<String?>(null)
    val utterances = mutableStateListOf<Utterance>()
    val names = mutableStateMapOf<Int, String>()
    val recordings = mutableStateListOf<String>()
    private var recJob: Job? = null

    init { refreshRecordings() }

    private fun checkReady(): Boolean {
        val c = getApplication<Application>()
        return ModelManager.isReady(c, settings.whisperUrl) && ModelManager.isReady(c, settings.segUrl) && ModelManager.isReady(c, settings.embUrl)
    }
    fun refreshReady() { ready = checkReady() }

    fun download() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val c = getApplication<Application>()
            val steps = listOf("Whisper" to settings.whisperUrl, "Separacion de voces" to settings.segUrl, "Huella de voz" to settings.embUrl)
            for ((i, st) in steps.withIndex()) {
                status = "Descargando ${st.first}..."
                ModelManager.ensure(c, st.second) { progress = (i + it) / steps.size }
            }
            ready = true; status = "Listo. Ya funciona sin internet."
        } catch (e: Throwable) { status = "Error: ${e.message}" }
    }

    private fun recDir() = File(getApplication<Application>().filesDir, "rec").apply { mkdirs() }
    fun file(name: String) = File(recDir(), name)

    fun refreshRecordings() {
        recordings.clear()
        recordings.addAll(recDir().listFiles { f -> f.name.endsWith(".wav") }?.map { it.name }?.sortedDescending() ?: emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startRec() {
        if (recording || processing) return
        recording = true; elapsed = 0.0
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date()) + ".wav"
        recJob = viewModelScope.launch(Dispatchers.IO) {
            val f = file(name)
            val min = AudioRecord.getMinBufferSize(Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val ar = AudioRecord(MediaRecorder.AudioSource.MIC, Wav.RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 32768))
            FileOutputStream(f).use { os ->
                os.write(Wav.header(0))
                ar.startRecording()
                val buf = ByteArray(8192)
                var total = 0L
                try {
                    while (isActive) {
                        val n = ar.read(buf, 0, buf.size)
                        if (n <= 0) continue
                        os.write(buf, 0, n); total += n
                        var peak = 0; var i = 0
                        while (i < n - 1) {
                            val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
                            peak = maxOf(peak, Math.abs(s)); i += 2
                        }
                        level = peak / 32768f
                        elapsed = total / 2.0 / Wav.RATE
                    }
                } finally { ar.stop(); ar.release() }
            }
            withContext(NonCancellable) {
                Wav.patch(f)
                recording = false
                withContext(Dispatchers.Main) {
                    refreshRecordings(); current = name
                    if (settings.autoProcess) process(name)
                }
            }
        }
    }

    fun stopRec() { recJob?.cancel() }

    fun process(name: String) {
        if (processing) return
        processing = true; progress = 0f; status = ""; current = name
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val res = Processor(getApplication(), settings).run(file(name)) { p, m -> progress = p; status = m }
                withContext(Dispatchers.Main) {
                    utterances.clear(); utterances.addAll(res); names.clear()
                    saveResult()
                }
            } catch (e: Throwable) { status = "Error: ${e.message}" }
            finally { processing = false }
        }
    }

    private fun json(name: String) = File(file(name).absolutePath.removeSuffix(".wav") + ".json")

    fun saveResult() {
        val n = current ?: return
        val arr = JSONArray()
        utterances.forEach { arr.put(JSONObject().put("s", it.speaker).put("t", it.text).put("a", it.start).put("b", it.end)) }
        val nm = JSONObject(); names.forEach { (k, v) -> nm.put(k.toString(), v) }
        json(n).writeText(JSONObject().put("u", arr).put("n", nm).toString())
    }

    fun open(name: String): Boolean {
        current = name
        utterances.clear(); names.clear()
        val j = json(name)
        if (!j.exists()) return false
        val o = JSONObject(j.readText())
        val arr = o.getJSONArray("u")
        for (i in 0 until arr.length()) {
            val x = arr.getJSONObject(i)
            utterances.add(Utterance(x.getInt("s"), x.getString("t"), x.getDouble("a"), x.getDouble("b")))
        }
        val nm = o.getJSONObject("n")
        nm.keys().forEach { names[it.toInt()] = nm.getString(it) }
        return true
    }

    fun delete(name: String) {
        file(name).delete(); json(name).delete()
        if (current == name) { current = null; utterances.clear(); names.clear() }
        refreshRecordings()
    }

    fun rename(id: Int, n: String) { names[id] = n; saveResult() }
    fun stats() = computeStats(utterances, names)

    fun transcript(): String = utterances.joinToString("\n") {
        "[" + mmss(it.start) + "] " + (names[it.speaker] ?: "Voz ${it.speaker + 1}") + ": " + it.text
    }

    fun resetModels() {
        File(getApplication<Application>().filesDir, "models").deleteRecursively(); ready = false
    }
}
