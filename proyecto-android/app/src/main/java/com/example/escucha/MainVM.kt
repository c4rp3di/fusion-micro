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
    var refining by mutableStateOf(false)
    var partial by mutableStateOf("")
    var level by mutableStateOf(0f)
    var elapsed by mutableStateOf(0.0)
    val utterances = mutableStateListOf<Utterance>()
    val names = mutableStateMapOf<Int, String>()
    var speakersFound by mutableStateOf<Int?>(null)
    val history = mutableStateListOf<String>()

    private var job: Job? = null
    private var started = 0L
    private var currentFile: File? = null
    private var lastSpeaker = 0

    init { refreshHistory() }

    private fun checkReady(): Boolean {
        val c = getApplication<Application>()
        val base = ModelManager.isReady(c, settings.modelUrl) && ModelManager.isReady(c, settings.embUrl)
        val seg = !settings.backgroundDiarization || ModelManager.isReady(c, settings.segUrl)
        return base && seg
    }
    fun refreshReady() { ready = checkReady() }

    fun download() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val steps = ArrayList<Pair<String, String>>()
            steps.add("modelo en vivo" to settings.modelUrl)
            steps.add("huella de voz" to settings.embUrl)
            if (settings.backgroundDiarization) steps.add("segmentacion de voces" to settings.segUrl)
            for ((i, st) in steps.withIndex()) {
                status = "Descargando ${st.first}..."
                ModelManager.ensure(getApplication(), st.second) { p -> progress = (i + p) / steps.size }
            }
            ready = true; status = "Listo. Ya funciona sin internet."
        } catch (e: Throwable) { status = "Error: ${e.message}" }
    }

    private fun dir() = File(getApplication<Application>().filesDir, "sessions").apply { mkdirs() }

    fun start() {
        if (listening || !ready) return
        listening = true; partial = ""; status = ""; speakersFound = null
        utterances.clear(); names.clear(); lastSpeaker = 0
        elapsed = 0.0; started = System.currentTimeMillis()
        val wav = File(dir(), "tmp_" + System.currentTimeMillis() + ".wav")
        currentFile = wav
        val engine = LiveEngine(getApplication(), settings, wav,
            onPartial = { t -> partial = t },
            onSentence = { text, sec ->
                val start = maxOf(0.0, sec - 3.0)
                utterances.add(Utterance(lastSpeaker, text, start, sec))
                partial = ""
            },
            onLevel = { lv -> level = lv })
        job = engine.loop(viewModelScope)
        viewModelScope.launch {
            while (listening) { elapsed = (System.currentTimeMillis() - started) / 1000.0; delay(500) }
        }
    }

    fun stop() {
        if (!listening) return
        listening = false; partial = ""; job?.cancel()
        val f = currentFile
        if (settings.backgroundDiarization && f != null && f.exists() && utterances.isNotEmpty()) {
            refining = true; progress = 0f; status = "Separando voces..."
            viewModelScope.launch(Dispatchers.Default) {
                try {
                    val d = Diarizer(getApplication(), settings)
                    val segs = d.segments(f, { p -> progress = p })
                    val n = d.apply(utterances, segs)
                    withContext(Dispatchers.Main) {
                        speakersFound = n
                        status = "Voces detectadas: $n"
                        if (settings.autoSave) saveSession()
                    }
                } catch (e: Throwable) { withContext(Dispatchers.Main) { status = "No se pudo separar voces: ${e.message}" } }
                finally { refining = false; progress = 0f; f.delete() }
            }
        } else if (settings.autoSave && utterances.isNotEmpty()) saveSession()
    }

    fun clear() { utterances.clear(); names.clear(); speakersFound = null; elapsed = 0.0 }

    fun stats() = computeStats(utterances, names)

    fun transcript(): String = utterances.joinToString("\n") {
        "[" + mmss(it.start) + "] " + (names[it.speaker] ?: "Voz ${it.speaker + 1}") + ": " + it.text
    }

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
