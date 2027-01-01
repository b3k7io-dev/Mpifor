package com.bekode.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
data class MediaProbeResult(
    val path: String,
    val durationSec: Double,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val hasAudio: Boolean,
    val hasVideo: Boolean,
    val mimeType: String,
    val bitrateBps: Long,
    val sizeBytes: Long,
)

data class KeyframePaletteResult(
    val frameCount: Int,
    val paletteHex: List<String>,
    val avgBrightness: Float,
    val estimatedCutSec: Double,
    val keyframeJpegs: List<ByteArray>,
)

object MediaPipeline {

    suspend fun probeMedia(file: File): MediaProbeResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "application/octet-stream"
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            MediaProbeResult(
                path = file.name,
                durationSec = durationMs / 1000.0,
                width = w,
                height = h,
                rotation = rot,
                hasAudio = hasAudio,
                hasVideo = hasVideo,
                mimeType = mime,
                bitrateBps = bitrate,
                sizeBytes = file.length(),
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Remuxes the audio track directly into an M4A file without re-encoding (low RAM, streaming buffer).
     */
    suspend fun extractAudio(srcFile: File, outFile: File): File = withContext(Dispatchers.IO) {
        outFile.parentFile?.mkdirs()
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(srcFile.absolutePath)
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    audioFormat = fmt
                    break
                }
            }
            require(audioTrack >= 0 && audioFormat != null) { "Source media has no audio track" }
            extractor.selectTrack(audioTrack)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocateDirect(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(muxTrack, buffer, info)
                extractor.advance()
            }
            outFile
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Trims a clip with hardware-accelerated Media3 Transformer.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun cutClip(
        context: Context,
        srcFile: File,
        outFile: File,
        startSec: Double,
        endSec: Double,
    ): File = withContext(Dispatchers.Main) {
        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()
        val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
        val endMs = (endSec * 1000.0).toLong().coerceAtLeast(startMs + 100L)

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(srcFile))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()

        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context.applicationContext)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(outFile)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (outFile.exists()) outFile.delete()
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()
            cont.invokeOnCancellation {
                transformer.cancel()
                if (outFile.exists()) outFile.delete()
            }
            transformer.start(mediaItem, outFile.absolutePath)
        }
    }

    /**
     * Extracts downscaled PCM16 16kHz mono samples (bounded to maxSeconds) for TinyASR JNI.
     */
    suspend fun decodePcm16Mono(srcFile: File, maxSeconds: Int = 180): ShortArray = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val maxSamples = maxSeconds * 16_000
        var pcmBuf = ShortArray(minOf(16_000 * 10, maxSamples))
        var pcmSize = 0
        try {
            extractor.setDataSource(srcFile.absolutePath)
            var audioTrack = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    fmt = f
                    break
                }
            }
            if (audioTrack < 0 || fmt == null) return@withContext ShortArray(0)
            extractor.selectTrack(audioTrack)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(fmt, null, null, 0)
                start()
            }
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val stride = (sampleRate / 16_000.0).coerceAtLeast(1.0)
            var accumulator = 0.0
            val ch = channels.coerceAtLeast(1)

            while (!outputDone && pcmSize < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val endPos = info.offset + info.size
                        outBuf.position(info.offset)
                        outBuf.limit(endPos)
                        val shortCount = info.size / 2
                        val frameCount = shortCount / ch
                        for (f in 0 until frameCount) {
                            accumulator += 1.0
                            if (accumulator >= stride) {
                                accumulator -= stride
                                var sum = 0
                                for (c in 0 until ch) {
                                    val idx = info.offset + (f * ch + c) * 2
                                    if (idx + 1 >= endPos) break
                                    val lo = outBuf.get(idx).toInt() and 0xFF
                                    val hi = outBuf.get(idx + 1).toInt()
                                    sum += ((hi shl 8) or lo).toShort().toInt()
                                }
                                if (pcmSize == pcmBuf.size) {
                                    val newSize = minOf(pcmBuf.size * 2, maxSamples)
                                    if (newSize <= pcmSize) break
                                    pcmBuf = pcmBuf.copyOf(newSize)
                                }
                                pcmBuf[pcmSize++] = (sum / ch).coerceIn(-32768, 32767).toShort()
                                if (pcmSize >= maxSamples) break
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            if (pcmSize == pcmBuf.size) pcmBuf else pcmBuf.copyOf(pcmSize)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Extracts up to [maxFrames] keyframes from local video and computes a 5-color palette.
     * Each bitmap is recycled immediately after sampling to honor the 4 GB RAM budget.
     */
    suspend fun analyzeLocalKeyframes(file: File, maxFrames: Int = 4): KeyframePaletteResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val jpegs = mutableListOf<ByteArray>()
        val colorBuckets = mutableMapOf<Int, Int>()
        var brightnessSum = 0.0
        var pixelSamples = 0
        try {
            retriever.setDataSource(file.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
            val count = maxFrames.coerceIn(1, 6)
            for (i in 0 until count) {
                val tUs = ((durMs * (i + 0.5) / count) * 1000.0).toLong()
                val raw = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val scaled = Bitmap.createScaledBitmap(raw, 216, 384, true)
                if (scaled !== raw) raw.recycle()
                try {
                    val step = 12
                    for (y in 0 until scaled.height step step) {
                        for (x in 0 until scaled.width step step) {
                            val px = scaled.getPixel(x, y)
                            val r = (Color.red(px) / 32) * 32
                            val g = (Color.green(px) / 32) * 32
                            val b = (Color.blue(px) / 32) * 32
                            val bucket = Color.rgb(r.coerceAtMost(255), g.coerceAtMost(255), b.coerceAtMost(255))
                            colorBuckets[bucket] = (colorBuckets[bucket] ?: 0) + 1
                            brightnessSum += (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                            pixelSamples++
                        }
                    }
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos)
                    jpegs.add(baos.toByteArray())
                } finally {
                    scaled.recycle()
                }
            }
            val top = colorBuckets.entries.sortedByDescending { it.value }.take(5).map {
                String.format("#%06X", it.key and 0xFFFFFF)
            }
            val avgBright = if (pixelSamples > 0) (brightnessSum / pixelSamples).toFloat() else 0f
            val estCut = if (jpegs.size > 1) {
                ((durMs / 1000.0) / (count * 2.5)).coerceIn(0.8, 6.0)
            } else 0.0
            KeyframePaletteResult(
                frameCount = jpegs.size,
                paletteHex = top,
                avgBrightness = avgBright,
                estimatedCutSec = String.format(java.util.Locale.US, "%.1f", estCut).toDoubleOrNull() ?: 0.0,
                keyframeJpegs = jpegs,
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Generates a lightweight normalized waveform array (0..1) from a real audio/video file.
     * Returns an empty list when no file or decodable audio track is present.
     */
    suspend fun computeWaveformBars(file: File?, barCount: Int = 24): List<Float> = withContext(Dispatchers.IO) {
        if (file == null || !file.exists()) return@withContext emptyList()
        val pcm = runCatching { decodePcm16Mono(file, maxSeconds = 60) }.getOrDefault(ShortArray(0))
        if (pcm.isEmpty()) return@withContext emptyList()
        val bucketSize = (pcm.size / barCount).coerceAtLeast(1)
        val raw = FloatArray(barCount) { b ->
            val start = b * bucketSize
            val end = ((b + 1) * bucketSize).coerceAtMost(pcm.size)
            var peak = 0
            for (i in start until end) {
                val a = kotlin.math.abs(pcm[i].toInt())
                if (a > peak) peak = a
            }
            peak.toFloat()
        }
        val maxVal = raw.maxOrNull()?.takeIf { it > 0f } ?: return@withContext emptyList()
        raw.map { (it / maxVal).coerceIn(0.12f, 1f) }
    }
}
