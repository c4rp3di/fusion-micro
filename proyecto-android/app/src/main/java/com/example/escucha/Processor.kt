package com.example.escucha

import android.content.Context
import com.k2fsa.sherpa.onnx.*
import java.io.File

class Processor(private val ctx: Context, private val s: Settings) {

    private data class Seg(var start: Float, var end: Float, val speaker: Int)

    private fun find(dir: File, suffix: String): File? = dir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(suffix) }

    fun run(wav: File, progress: (Float, String) -> Unit): List<Utterance> {
        progress(0f, "Leyendo audio...")
        val samples = Wav.read(wav)
        if (samples.size < Wav.RATE) return emptyList()

        val segDir = ModelManager.pathFor(ctx, s.segUrl)
        val segModel = find(segDir, "model.onnx") ?: find(segDir, "model.int8.onnx") ?: error("Falta modelo de segmentacion")
        val embModel = ModelManager.pathFor(ctx, s.embUrl)
        val clustering = if (s.numSpeakers > 0) FastClusteringConfig(numClusters = s.numSpeakers)
                         else FastClusteringConfig(threshold = s.threshold)
        val dcfg = OfflineSpeakerDiarizationConfig(
            segmentation = OfflineSpeakerSegmentationModelConfig(
                pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(model = segModel.absolutePath),
                numThreads = 2),
            embedding = SpeakerEmbeddingExtractorConfig(model = embModel.absolutePath, numThreads = 2),
            clustering = clustering)
        val sd = OfflineSpeakerDiarization(config = dcfg)
        val raw = sd.processWithCallback(samples, callback = { done: Int, total: Int, _: Long ->
            progress(0.35f * done / maxOf(total, 1), "Separando voces..."); 0 })
        sd.release()

        val segs = raw.map { Seg(it.start, it.end, it.speaker) }.sortedBy { it.start }
        val merged = ArrayList<Seg>()
        for (g in segs) {
            val last = merged.lastOrNull()
            if (last != null && last.speaker == g.speaker && g.start - last.end <= s.mergeGap && g.end - last.start <= 25f) last.end = g.end
            else merged.add(Seg(g.start, g.end, g.speaker))
        }
        val pieces = ArrayList<Seg>()
        for (g in merged) {
            var a = g.start
            while (g.end - a > 28f) { pieces.add(Seg(a, a + 28f, g.speaker)); a += 28f }
            if (g.end - a >= s.minSeg) pieces.add(Seg(a, g.end, g.speaker))
        }

        val wdir = ModelManager.pathFor(ctx, s.whisperUrl)
        val enc = find(wdir, "encoder.int8.onnx") ?: find(wdir, "encoder.onnx") ?: error("Falta encoder whisper")
        val dec = find(wdir, "decoder.int8.onnx") ?: find(wdir, "decoder.onnx") ?: error("Falta decoder whisper")
        val tok = find(wdir, "tokens.txt") ?: error("Falta tokens whisper")
        val mcfg = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(encoder = enc.absolutePath, decoder = dec.absolutePath,
                language = s.language, task = "transcribe"),
            tokens = tok.absolutePath, numThreads = s.threads, provider = "cpu", modelType = "whisper")
        val rec = OfflineRecognizer(config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = Wav.RATE, featureDim = 80), modelConfig = mcfg))

        val out = ArrayList<Utterance>()
        for ((i, p) in pieces.withIndex()) {
            progress(0.35f + 0.65f * i / maxOf(pieces.size, 1), "Transcribiendo ${i + 1}/${pieces.size}...")
            val a = (p.start * Wav.RATE).toInt().coerceIn(0, samples.size)
            val b = (p.end * Wav.RATE).toInt().coerceIn(a, samples.size)
            if (b - a < Wav.RATE / 4) continue
            val st = rec.createStream()
            st.acceptWaveform(samples.copyOfRange(a, b), Wav.RATE)
            rec.decode(st)
            val text = rec.getResult(st).text.trim()
            st.release()
            if (text.isNotEmpty()) out.add(Utterance(p.speaker, text, p.start.toDouble(), p.end.toDouble()))
        }
        rec.release()
        progress(1f, "Listo")
        return out
    }
}
