package com.example.escucha

import android.annotation.SuppressLint
import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import java.io.File

class LiveEngine(private val app: Application, private val s: Settings,
                 private val onPartial: (String) -> Unit,
                 private val onSentence: (String, FloatArray) -> Unit,
                 private val onLevel: (Float) -> Unit) {

    private fun find(dir: File, vararg suffix: String): File? =
        dir.walkTopDown().firstOrNull { f -> f.isFile && suffix.any { f.name.endsWith(it) } }

    fun loop(scope: CoroutineScope) = scope.launch(Dispatchers.Default) {
        val dir = ModelManager.pathFor(app, s.modelUrl)
        val enc = find(dir, "encoder.int8.onnx", "encoder.onnx") ?: error("Falta encoder")
        val dec = find(dir, "decoder.int8.onnx", "decoder.onnx") ?: error("Falta decoder")
        val joi = find(dir, "joiner.int8.onnx", "joiner.onnx") ?: error("Falta joiner")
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

        val embPath = ModelManager.pathFor(app, s.embUrl)
        val extractor = SpeakerEmbeddingExtractor(
            SpeakerEmbeddingExtractorConfig(model = embPath.absolutePath, numThreads = 1))

        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val ar = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16384))
        ar.startRecording()
        val buf = ByteArray(3200)               // 0,1 s
        val utt = ArrayList<Float>()            // audio de la frase en curso
        try {
            while (isActive) {
                val n = ar.read(buf, 0, buf.size)
                if (n <= 0) continue
                val floats = FloatArray(n / 2)
                var peak = 0
                var i = 0
                var k = 0
                while (i < n - 1) {
                    val v = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort().toInt()
                    peak = maxOf(peak, Math.abs(v))
                    floats[k++] = v / 32768f
                    i += 2
                }
                onLevel(peak / 32768f)
                utt.addAll(floats.toList())
                if (utt.size > 16000 * 30) utt.subList(0, utt.size - 16000 * 30).clear()

                rec.acceptWaveform(stream, floats, 16000)
                while (rec.isReady(stream)) rec.decode(stream)
                val partial = rec.getResult(stream).text
                if (s.showPartial) withContext(Dispatchers.Main) { onPartial(partial) }

                if (rec.isEndpoint(stream)) {
                    val text = partial.trim()
                    rec.reset(stream)
                    if (text.isNotEmpty()) {
                        val audio = utt.toFloatArray()
                        utt.clear()
                        val emb = try {
                            val es = extractor.createStream()
                            es.acceptWaveform(audio)
                            extractor.compute(es).also { es.release() }
                        } catch (e: Throwable) { DoubleArray(0) }
                        withContext(Dispatchers.Main) { onSentence(text, if (emb.isNotEmpty()) FloatArray(emb.size) { emb[it].toFloat() } else FloatArray(0)) }
                    } else utt.clear()
                }
            }
        } finally {
            ar.stop(); ar.release()
            rec.release(); stream.release()
            extractor.release()
        }
    }
}
