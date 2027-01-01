package com.bekode.app.engine

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.bekode.app.core.RenderPreset
import com.bekode.app.core.RenderProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/**
 * Streaming single-frame MP4 exporter strictly budgeted for 4 GB RAM devices:
 * - Never buffers all frames in memory.
 * - Reuses ONE offscreen WebView + ONE Bitmap/Canvas across the entire render.
 * - Checks ActivityManager.MemoryInfo and auto-downscales resolution when memory is tight.
 * - Encodes H.264 directly through MediaCodec -> MediaMuxer and cleans temp files on cancel/error.
 */
class VideoExportEngine(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {

    @Volatile private var lowMemorySignal = false

    fun notifyTrimMemory(level: Int) {
        lowMemorySignal = level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
    }

    suspend fun exportCompositionToMp4(
        compositionHtml: String,
        compositionId: String,
        durationSec: Double,
        preset: RenderPreset,
        sourceVideoFile: File?,
        withGraphics: Boolean,
        outputFile: File,
        lowRamSafeMode: Boolean,
        onProgress: (RenderProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.Default) {
        val tempFile = File(outputFile.parentFile, "${outputFile.nameWithoutExtension}.tmp.mp4")
        outputFile.parentFile?.mkdirs()
        if (tempFile.exists()) tempFile.delete()

        var webView: WebView? = null
        var frameBitmap: Bitmap? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            val (targetW, targetH, scaledNote) = selectSafeDimensions(preset, lowRamSafeMode)
            val fps = preset.fps
            val totalFrames = (durationSec * fps).toInt().coerceAtLeast(1)

            onProgress(
                RenderProgress(
                    isRunning = true,
                    currentFrame = 0,
                    totalFrames = totalFrames,
                    percent = 0,
                    scaledResolution = scaledNote,
                )
            )

            // Initialize ONE hidden WebView sized to targetW x targetH
            webView = withContext(Dispatchers.Main) {
                createOffscreenWebView(targetW, targetH, compositionHtml)
            }

            // Prepare H.264 encoder using ByteBuffer input (YUV420 converted from reusable ARGB Bitmap)
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, targetW, targetH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, if (scaledNote != null) 4_000_000 else preset.bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var muxerStarted = false

            // Single reusable Bitmap & pixel scratch arrays (NEVER accumulate frames!)
            frameBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frameBitmap)
            val argbBuffer = IntArray(targetW * targetH)
            val yuvBuffer = ByteArray(targetW * targetH * 3 / 2)
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps

            for (i in 0 until totalFrames) {
                if (!coroutineContext.isActive) throw CancellationException("Export cancelled")

                val timeSec = i.toDouble() / fps
                if (withGraphics) {
                    withContext(Dispatchers.Main) {
                        seekAndDraw(webView, compositionId, timeSec, canvas)
                    }
                } else {
                    canvas.drawColor(Color.rgb(7, 11, 20))
                }

                // Convert single frame ARGB -> NV12/I420 YUV
                frameBitmap.getPixels(argbBuffer, 0, targetW, 0, 0, targetW, targetH)
                argbToI420(argbBuffer, yuvBuffer, targetW, targetH)

                val inIdx = encoder.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = encoder.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    val len = minOf(inBuf.capacity(), yuvBuffer.size)
                    inBuf.put(yuvBuffer, 0, len)
                    encoder.queueInputBuffer(
                        inIdx,
                        0,
                        len,
                        i * frameDurationUs,
                        if (i == totalFrames - 1) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                    )
                }

                drainLoop@ while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> break@drainLoop
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0 && muxerStarted &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break@drainLoop
                        }
                    }
                }

                if (i % 2 == 0 || i == totalFrames - 1) {
                    val pct = (((i + 1).toFloat() / totalFrames) * 100f).toInt().coerceIn(0, 100)
                    onProgress(
                        RenderProgress(
                            isRunning = true,
                            currentFrame = i + 1,
                            totalFrames = totalFrames,
                            percent = pct,
                            scaledResolution = scaledNote,
                        )
                    )
                }

                if (lowMemorySignal && i % 10 == 0) {
                    System.gc()
                }
            }

            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null

            // Optional streaming audio passthrough mux if source video has audio
            val finalFile = if (sourceVideoFile != null && sourceVideoFile.exists()) {
                muxWithOptionalAudio(tempFile, sourceVideoFile, outputFile)
            } else {
                moveOrCopyFile(tempFile, outputFile)
            }
            if (tempFile.exists()) tempFile.delete()

            onProgress(
                RenderProgress(
                    isRunning = false,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames,
                    percent = 100,
                    outputPath = finalFile.absolutePath,
                    scaledResolution = scaledNote,
                )
            )
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            onProgress(RenderProgress(isRunning = false, error = e.message ?: "Export failed"))
            Result.failure(e)
        } finally {
            runCatching { frameBitmap?.recycle() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { muxer?.release() }
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.let { wv ->
                        wv.stopLoading()
                        wv.webViewClient = WebViewClient()
                        wv.loadUrl("about:blank")
                        wv.clearHistory()
                        wv.removeAllViews()
                        wv.destroy()
                    }
                }
            }
        }
    }

    private fun selectSafeDimensions(preset: RenderPreset, lowRamSafeMode: Boolean): Triple<Int, Int, String?> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val availMb = mi.availMem / (1024L * 1024L)
        val scale = when {
            lowRamSafeMode && (mi.lowMemory || availMb < 900L || lowMemorySignal) && maxOf(preset.width, preset.height) > 960 -> 0.5f
            lowRamSafeMode && maxOf(preset.width, preset.height) >= 1920 && availMb < 1400L -> 0.6667f
            else -> 1f
        }
        return if (scale < 1f) {
            val w = ((preset.width * scale).toInt() / 2) * 2
            val h = ((preset.height * scale).toInt() / 2) * 2
            Triple(w.coerceAtLeast(320), h.coerceAtLeast(320), "${w}x${h}")
        } else {
            Triple(preset.width, preset.height, null)
        }
    }

    private suspend fun createOffscreenWebView(width: Int, height: Int, html: String): WebView {
        val wv = WebView(context).apply {
            setBackgroundColor(Color.rgb(7, 11, 20))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            layout(0, 0, width, height)
            measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, width, height)
        }
        withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine { cont ->
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true && cont.isActive) cont.resume(Unit)
                    }
                }
                cont.invokeOnCancellation { runCatching { wv.stopLoading() } }
                wv.loadDataWithBaseURL("https://appassets.androidplatform.net/", html, "text/html", "UTF-8", null)
            }
        }
        delay(80)
        return wv
    }

    private suspend fun seekAndDraw(wv: WebView, compId: String, timeSec: Double, canvas: Canvas) {
        withTimeoutOrNull(2_500L) {
            suspendCancellableCoroutine { cont ->
                val js = "(function(){var tl=window.__timelines&&window.__timelines['$compId'];if(tl&&tl.seek){tl.seek($timeSec);}return true;})();"
                wv.evaluateJavascript(js) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
        canvas.drawColor(Color.rgb(7, 11, 20))
        wv.draw(canvas)
    }

    private fun moveOrCopyFile(src: File, dst: File): File {
        if (dst.exists()) dst.delete()
        if (!src.renameTo(dst)) {
            src.copyTo(dst, overwrite = true)
            src.delete()
        }
        return dst
    }

    private fun muxWithOptionalAudio(videoOnly: File, sourceWithAudio: File, outFile: File): File {
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            vExt.setDataSource(videoOnly.absolutePath)
            aExt.setDataSource(sourceWithAudio.absolutePath)
            var vTrack = -1
            var aTrack = -1
            for (i in 0 until vExt.trackCount) {
                val m = vExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("video/")) { vTrack = i; break }
            }
            for (i in 0 until aExt.trackCount) {
                val m = aExt.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("audio/")) { aTrack = i; break }
            }
            if (vTrack < 0 || aTrack < 0) {
                if (outFile.exists()) outFile.delete()
                videoOnly.renameTo(outFile)
                return outFile
            }
            if (outFile.exists()) outFile.delete()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val mV = muxer.addTrack(vExt.getTrackFormat(vTrack))
            val mA = muxer.addTrack(aExt.getTrackFormat(aTrack))
            vExt.selectTrack(vTrack)
            aExt.selectTrack(aTrack)
            muxer.start()

            val buf = ByteBuffer.allocateDirect(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val n = vExt.readSampleData(buf, 0)
                if (n < 0) break
                info.set(0, n, vExt.sampleTime, vExt.sampleFlags)
                muxer.writeSampleData(mV, buf, info)
                vExt.advance()
            }
            while (true) {
                val n = aExt.readSampleData(buf, 0)
                if (n < 0) break
                info.set(0, n, aExt.sampleTime, aExt.sampleFlags)
                muxer.writeSampleData(mA, buf, info)
                aExt.advance()
            }
            muxer.stop()
            outFile
        } catch (_: Exception) {
            if (outFile.exists()) outFile.delete()
            videoOnly.copyTo(outFile, overwrite = true)
            outFile
        } finally {
            runCatching { muxer?.release() }
            runCatching { vExt.release() }
            runCatching { aExt.release() }
        }
    }

    private fun argbToI420(argb: IntArray, out: ByteArray, w: Int, h: Int) {
        val frameSize = w * h
        var yIdx = 0
        var uIdx = frameSize
        var vIdx = frameSize + frameSize / 4
        var rowOffset = 0
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = argb[rowOffset + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIdx++] = y.coerceIn(0, 255).toByte()
                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    out[uIdx++] = u.coerceIn(0, 255).toByte()
                    out[vIdx++] = v.coerceIn(0, 255).toByte()
                }
            }
            rowOffset += w
        }
    }

    /**
     * Optional remote render trigger targeting an external @hyperframes/producer server.
     */
    suspend fun submitRemoteRender(
        serverUrl: String,
        compositionHtml: String,
        preset: RenderPreset,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(serverUrl.isNotBlank()) { "External producer URL is empty" }
            val payload = JSONObject().apply {
                put("html", compositionHtml)
                put("width", preset.width)
                put("height", preset.height)
                put("fps", preset.fps)
                put("format", "mp4")
            }
            val url = "${serverUrl.trimEnd('/')}/api/render"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Remote server HTTP ${resp.code}")
                resp.body?.string().orEmpty().ifBlank { "Job accepted" }
            }
        }
    }
}
