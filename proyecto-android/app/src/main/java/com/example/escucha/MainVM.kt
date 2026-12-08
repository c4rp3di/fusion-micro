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
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.SpeakerModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainVM(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    var ready by mutableStateOf(ModelManager.isReady(app, settings.modelUrl) && ModelManager.isReady(app, settings.spkUrl))
    var progress by mutableStateOf(0f)
    var status by mutableStateOf("")
    var listening by mutableStateOf(false)
    var partial by mutableStateOf("")
    var level by mutableStateOf(0f)
    val utterances = mutableStateListOf<Utterance>()
    val names = mutableStateMapOf<Int, String>()
    val history = mutableStateListOf<String>()

    private var model: Model? = null
    private var spk: SpeakerModel? = null
    private var job: Job? = null
    private val bank = SpeakerBank(settings.threshold, settings.maxSpeakers)
    private var lastSpeaker = 0

    init { refreshHistory() }

    fun download() = viewModelScope.launch(Dispatchers.IO) {
        try {
            status = "Descargando modelo de voz..."
            ModelManager.ensure(getApplication(), settings.modelUrl) { progress = it * 0.8f }
            status = "Descargando modelo de voces..."
            ModelManager.ensure(getApplication(), settings.spkUrl) { progress = 0.8f + it * 0.2f }
            ready = true; status = "Listo. Ya funciona sin internet."
        } catch (e: Exception) { status = "Error: ${e.message}" }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (listening || !ready) return
        listening = true
        bank.threshold = settings.threshold; bank.max = settings.maxSpeakers
        job = viewModelScope.launch(Dispatchers.Default) {
            val ctx = getApplication<Application>()
            if (model == null) {
                model = Model(ModelManager.dirFor(ctx, settings.modelUrl).absolutePath)
                spk = SpeakerModel(ModelManager.dirFor(ctx, settings.spkUrl).absolutePath)
            }
            val rec = Recognizer(model, 16000f, spk)
            rec.setWords(true)
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val ar = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192))
            ar.startRecording()
            val buf = ByteArray(4096)
            try {
                while (isActive) {
                    val n = ar.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    var peak = 0
                    var i = 0
                    while (i < n - 1) {
                        val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
                        peak = maxOf(peak, Math.abs(s))
                        i += 2
                    }
                    level = peak / 32768f
                    if (rec.acceptWaveForm(buf, n)) handle(JSONObject(rec.result))
                    else if (settings.showPartial) partial = JSONObject(rec.partialResult).optString("partial")
                }
            } finally {
                ar.stop(); ar.release()
                handle(JSONObject(rec.finalResult)); rec.close(); partial = ""
            }
        }
    }

    private fun handle(j: JSONObject) {
        val text = j.optString("text").trim()
        partial = ""
        if (text.isEmpty()) return
        val words = j.optJSONArray("result")
        val st = words?.optJSONObject(0)?.optDouble("start") ?: 0.0
        val en = words?.optJSONObject(words.length() - 1)?.optDouble("end") ?: st
        val n = text.split(" ").size
        val v = j.optJSONArray("spk")
        val id = if (v != null && n >= settings.minWords) {
            bank.assign(DoubleArray(v.length()) { v.getDouble(it) })
        } else lastSpeaker
        lastSpeaker = id
        utterances.add(Utterance(id, text, st, en, System.currentTimeMillis()))
    }

    fun stop() {
        job?.cancel(); listening = false
        if (settings.autoSave && utterances.isNotEmpty()) saveSession()
    }

    fun clear() { utterances.clear(); names.clear(); bank.reset(); lastSpeaker = 0 }

    fun stats() = computeStats(utterances, names)

    fun transcript(): String {
        val f = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return utterances.joinToString("\n") {
            "[${f.format(Date(it.wallMs))}] ${names[it.speaker] ?: "Voz ${it.speaker + 1}"}: ${it.text}"
        }
    }

    private fun dir() = File(getApplication<Application>().filesDir, "sessions").apply { mkdirs() }

    fun saveSession() {
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
        val st = stats().joinToString("\n") {
            it.name + ": " + it.words + " palabras, " + "%.0f".format(it.seconds) + " s, " + it.turns + " turnos, " + "%.0f".format(it.share * 100) + "%"
        }
        File(dir(), "$name.txt").writeText("ESTADISTICAS\n$st\n\nTRANSCRIPCION\n${transcript()}")
        refreshHistory()
    }

    fun refreshHistory() { history.clear(); history.addAll(dir().listFiles()?.map { it.name }?.sortedDescending() ?: emptyList()) }
    fun readSession(n: String) = File(dir(), n).readText()
    fun deleteSession(n: String) { File(dir(), n).delete(); refreshHistory() }

    fun resetModels() {
        val ctx = getApplication<Application>()
        File(ctx.filesDir, "models").deleteRecursively(); model = null; spk = null; ready = false
    }
}
