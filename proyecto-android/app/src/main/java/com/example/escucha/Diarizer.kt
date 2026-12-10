package com.example.escucha

import android.content.Context
import com.k2fsa.sherpa.onnx.*
import java.io.File

class Diarizer(private val ctx: Context, private val s: Settings) {

    data class Seg(val start: Double, val end: Double, val speaker: Int)

    private fun find(dir: File, vararg suffix: String): File? =
        dir.walkTopDown().firstOrNull { f -> f.isFile && suffix.any { f.name.endsWith(it) } }

    fun segments(wav: File, onProgress: (Float) -> Unit): List<Seg> {
        val samples = Wav.read(wav)
        if (samples.size < Wav.RATE) return emptyList()
        val segDir = ModelManager.pathFor(ctx, s.segUrl)
        val segModel = find(segDir, "model.onnx", "model.int8.onnx") ?: error("Falta modelo de segmentacion")
        val embModel = ModelManager.pathFor(ctx, s.embUrl)
        val clustering = if (s.numSpeakers > 0) FastClusteringConfig(numClusters = s.numSpeakers)
                         else FastClusteringConfig(threshold = s.threshold)
        val cfg = OfflineSpeakerDiarizationConfig(
            segmentation = OfflineSpeakerSegmentationModelConfig(
                pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(model = segModel.absolutePath),
                numThreads = 2),
            embedding = SpeakerEmbeddingExtractorConfig(model = embModel.absolutePath, numThreads = 2),
            clustering = clustering)
        val sd = OfflineSpeakerDiarization(config = cfg)
        val raw = sd.processWithCallback(samples, callback = { done: Int, total: Int, _: Long ->
            onProgress(done.toFloat() / maxOf(total, 1)); 0 })
        sd.release()
        return raw.map { Seg(it.start.toDouble(), it.end.toDouble(), it.speaker) }
    }

    /** Reasigna cada frase a la voz con mas solape en el tiempo. */
    fun apply(list: List<Utterance>, segs: List<Seg>): Int {
        for (u in list) {
            var best = -1; var bestOverlap = 0.0
            for (g in segs) {
                val a = maxOf(u.start, g.start)
                val b = minOf(u.end, g.end)
                val ov = b - a
                if (ov > bestOverlap) { bestOverlap = ov; best = g.speaker }
            }
            if (best >= 0 && bestOverlap > 0.0) u.speaker = best
        }
        return segs.map { it.speaker }.distinct().size
    }
}
