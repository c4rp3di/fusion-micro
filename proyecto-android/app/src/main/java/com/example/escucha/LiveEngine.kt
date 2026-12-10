package com.example.escucha

import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream

class LiveEngine(private val app: Application, private val s: Settings,
                 private val wav: File,
                 private val onPartial: (String) -> Unit,
                 private val onSentence: (String, Double) -> Unit,
                 private val onLevel: (Float) -> Unit) {

    private fun find(dir: File, vararg suffix: String): File? =
        dir.walkTopDown().firstOrNull { f -> f.isFile && suffix.any { f.name.endsWith(it) } }

    fun loop(scope: CoroutineScope) = scope.launch(Dispatchers.Default) {
        val dir = ModelManager.pathFor(app, s.modelUrl)
        val enc = find(dir, "encoder.int8.onnx", "encoder.onnx") ?: error("Falta encoder del modelo en vivo")
        val dec = find(dir, "decoder.int8.onnx", "decoder.onnx") ?: error("Falta decoder del modelo en vivo")
        val joi = find(dir, "joiner.int8.onnx", "joiner.onnx") ?: error("Falta joiner del modelo en vivo")
        val tok = find(dir, "tokens.txt") ?: error("Falta tokens.txt")
        val cfg = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = enc.absolutePath, decoder = dec.absolutePath, joiner = joi.absolutePath),
                tokens = tok.absolutePath, numThreads = s.threads, modelType = "zipformer"),
            endpointConfig = EndpointConfig(rule1 = s.rule1, rule2 = s.rule2, rule3 = 20f),
            enableEndpoint = true,
            decodingMethod = "greedy_search")
        val rec = OnlineRecognizer(config = cfg)
        val stream = rec.createStream()

        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val ar = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16384))
        val buf = ByteArray(3200)
        var sent = 0.0
        var total = 0L
        FileOutputStream(wav).use { os ->
            os.write(Wav.header(0))
            ar.startRecording()
            try {
                while (isActive) {
                    val n = ar.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    os.write(buf, 0, n); total += n
                    val floats = FloatArray(n / 2)
                    var peak = 0; var i = 0; var k = 0
                    while (i < n - 1) {
                        val v = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
                        peak = maxOf(peak, Math.abs(v))
                        floats[k++] = v / 32768f; i += 2
                    }
                    onLevel(peak / 32768f)
                    rec.acceptWaveform(stream, floats, 16000)
                    while (rec.isReady(stream)) rec.decode(stream)
                    val text = rec.getResult(stream).text
                    if (s.showPartial) withContext(Dispatchers.Main) { onPartial(text) }
                    if (rec.isEndpoint(stream)) {
                        val t = text.trim()
                        val now = total / 2.0 / 16000
                        rec.reset(stream)
                        if (t.isNotEmpty()) {
                            withContext(Dispatchers.Main) { onSentence(t, now) }
                            sent = now
                        }
                    }
                }
            } finally { ar.stop(); ar.release() }
        }
        Wav.patch(wav)
        rec.release(); stream.release()
    }
}
