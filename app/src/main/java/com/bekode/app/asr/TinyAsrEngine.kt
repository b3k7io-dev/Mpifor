package com.bekode.app.asr

import android.content.Context
import android.net.Uri
import com.bekode.app.core.TranscriptResult
import com.bekode.app.engine.MediaPipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Clean JNI declaration for TinyASR (aarch64-linux-android + Silero VAD + optional TinyLID).
 * Missing libtinyasr.so is caught safely so builds and non-native runs never crash.
 * See TINYASR_SETUP.md for exact placement of libtinyasr.so/.a and *.tzf packs.
 */
object TinyAsrNative {
    @Volatile
    var isLibraryLoaded: Boolean = false
        private set

    init {
        isLibraryLoaded = runCatching {
            System.loadLibrary("tinyasr")
            true
        }.getOrDefault(false)
    }

    external fun nativeInit(
        modelPath: String,
        vadPath: String,
        lidPath: String,
        useTinyLid: Boolean,
        vadThreshold: Float,
    ): Long

    external fun nativeTranscribePcm16(
        handle: Long,
        pcm16Mono16k: ShortArray,
        sampleCount: Int,
        languageHint: String,
    ): String

    external fun nativeRelease(handle: Long)
}

data class TinyAsrPackInfo(
    val code: String,
    val label: String,
    val sizeMb: Int,
    val filename: String,
    val isInstalled: Boolean,
)

/**
 * Enforces strict single-model residency (~30–46 MB RAM max).
 * Unloads the native handle immediately in finally{} after every transcription call.
 */
class TinyAsrEngine(private val context: Context) {
    private val modelMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    val modelsDir: File = File(context.filesDir, "models/tinyasr").apply { mkdirs() }

    fun availablePacks(): List<TinyAsrPackInfo> = listOf(
        TinyAsrPackInfo("ru", "RU", 35, "tinyasr_ru.tzf", File(modelsDir, "tinyasr_ru.tzf").exists()),
        TinyAsrPackInfo("en", "EN", 30, "tinyasr_en.tzf", File(modelsDir, "tinyasr_en.tzf").exists()),
        TinyAsrPackInfo("uz", "UZ", 32, "tinyasr_uz.tzf", File(modelsDir, "tinyasr_uz.tzf").exists()),
    )

    fun hasSileroVad(): Boolean =
        File(modelsDir, "silero_vad.onnx").exists() || File(modelsDir, "silero_vad.tzf").exists()

    fun importPackUri(uri: Uri, targetFilename: String): Result<File> = runCatching {
        val safeName = targetFilename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(modelsDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
        } ?: error("Unable to open selected pack")
        dest
    }

    suspend fun transcribeFile(
        mediaFile: File,
        languageCode: String,
        useTinyLid: Boolean,
        vadThreshold: Float,
    ): Result<TranscriptResult> = modelMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val modelFile = File(modelsDir, "tinyasr_${languageCode.lowercase()}.tzf")
                val vadFile = File(modelsDir, "silero_vad.onnx").takeIf { it.exists() }
                    ?: File(modelsDir, "silero_vad.tzf")
                val lidFile = File(modelsDir, "tinylid.tzf")

                if (!TinyAsrNative.isLibraryLoaded) {
                    error("libtinyasr.so not bundled yet. Place arm64-v8a binary in app/src/main/jniLibs/arm64-v8a/ (see TINYASR_SETUP.md).")
                }
                if (!modelFile.exists()) {
                    error("Model pack missing: ${modelFile.name}. Download or import it in Settings → TinyASR.")
                }

                val pcm = MediaPipeline.decodePcm16Mono(mediaFile)
                if (pcm.isEmpty()) error("No decodable audio stream found in ${mediaFile.name}")

                var handle = 0L
                try {
                    handle = TinyAsrNative.nativeInit(
                        modelPath = modelFile.absolutePath,
                        vadPath = if (vadFile.exists()) vadFile.absolutePath else "",
                        lidPath = if (lidFile.exists()) lidFile.absolutePath else "",
                        useTinyLid = useTinyLid && lidFile.exists(),
                        vadThreshold = vadThreshold,
                    )
                    if (handle == 0L) error("TinyASR nativeInit returned null handle")
                    val rawJson = TinyAsrNative.nativeTranscribePcm16(handle, pcm, pcm.size, languageCode)
                    json.decodeFromString(TranscriptResult.serializer(), rawJson)
                } finally {
                    if (handle != 0L) {
                        runCatching { TinyAsrNative.nativeRelease(handle) }
                    }
                }
            }
        }
    }
}
