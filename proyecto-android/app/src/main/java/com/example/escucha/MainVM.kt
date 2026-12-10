package com.example.escucha

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainVM(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    var ready by mutableStateOf(checkReady())
    var progress by mutableStateOf(0f)
    var status by mutableStateOf("")
    var listening by mutableStateOf(false)
    var partial by mutableStateOf("")
    var level by mutableStateOf(0f)
    var elapsed by mutableStateOf(0.0)
    val utterances = mutableStateListOf<Utterance>()
    val names = mutableStateMapOf<Int, String>()
    val history = mutableStateListOf<String>()

    private var job: Job? = null
    private var started = 0L
    private val bank = SpeakerBank(settings.threshold, settings.maxSpeakers)
    private var lastSpeaker = 0
    private var lastEnd = 0.0

    init { refreshHistory() }

    private fun checkReady(): Boolean {
        val c = getApplication<Application>()
        return ModelManager.isReady(c, settings.modelUrl) && ModelManager.isReady(c, settings.embUrl)
    }
    fun refreshReady() { ready = checkReady() }

    fun download() = viewModelScope.launch(Dispatchers.IO) {
        try {
            status = "Descargando modelo en vivo..."
            ModelManager.ensure(getApplication(), settings.modelUrl) { progress = it * 0.75f }
            status = "Descargando huella de voz..."
            ModelManager.ensure(getApplication(), settings.embUrl) { progress = 0.75f + it * 0.25f }
            ready = true; status = "Listo. Ya funciona sin internet."
        } catch (e: Throwable) { status = "Error: ${e.message}" }
    }

    fun start() {
        if (listening || !ready) return
        listening = true; partial = ""; status = ""
        elapsed = 0.0; started = System.currentTimeMillis()
        bank.threshold = settings.threshold; bank.max = settings.maxSpeakers
        val engine = LiveEngine(getApplication(), settings,
            onPartial = { partial = it },
            onSentence = { text, emb ->
                val n = text.split(" ").count { it.isNotBlank() }
                val id = if (emb.isNotEmpty() && n >= settings.minWords) bank.assign(DoubleArray(emb.size) { emb[it].toDouble() }) else lastSpeaker
                lastSpeaker = id
                val sec = (System.currentTimeMillis() - started) / 1000.0
                utterances.add(Utterance(id, text, lastEnd, sec))
                lastEnd = sec
                partial = ""
            },
            onLevel = { level = it })
        job = engine.loop(viewModelScope)
        viewModelScope.launch {
            while (listening) { elapsed = (System.currentTimeMillis() - started) / 1000.0; delay(500) }
        }
    }

    fun stop() {
        listening = false; job?.cancel(); partial = ""
        if (settings.autoSave && utterances.isNotEmpty()) saveSession()
    }

    fun clear() { utterances.clear(); names.clear(); bank.reset(); lastSpeaker = 0; lastEnd = 0.0; elapsed = 0.0 }

    fun stats() = computeStats(utterances, names)

    fun transcript(): String = utterances.joinToString("\n") {
        "[" + mmss(it.start) + "] " + (names[it.speaker] ?: "Voz ${it.speaker + 1}") + ": " + it.text
    }

    private fun dir() = File(getApplication<Application>().filesDir, "sessions").apply { mkdirs() }

    fun saveSession() {
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())
        val arr = JSONArray()
        utterances.forEach { arr.put(JSONObject().put("s", it.speaker).put("t", it.text).put("a", it.start).put("b", it.end)) }
        val nm = JSONObject(); names.forEach { (k, v) -> nm.put(k.toString(), v) }
        File(dir(), "$name.json").writeText(JSONObject().put("u", arr).put("n", nm).toString())
        refreshHistory()
    }

    fun refreshHistory() { history.clear(); history.addAll(dir().listFiles { f -> f.name.endsWith(".json") }?.map { it.name }?.sortedDescending() ?: emptyList()) }

    fun open(name: String) {
        val o = JSONObject(File(dir(), name).readText())
        utterances.clear(); names.clear()
        val arr = o.getJSONArray("u")
        for (i in 0 until arr.length()) {
            val x = arr.getJSONObject(i)
            utterances.add(Utterance(x.getInt("s"), x.getString("t"), x.getDouble("a"), x.getDouble("b")))
        }
        val nm = o.getJSONObject("n")
        nm.keys().forEach { names[it.toInt()] = nm.getString(it) }
    }

    fun deleteSession(n: String) { File(dir(), n).delete(); refreshHistory() }
    fun rename(id: Int, n: String) { names[id] = n }

    fun resetModels() { File(getApplication<Application>().filesDir, "models").deleteRecursively(); ready = false }
}
