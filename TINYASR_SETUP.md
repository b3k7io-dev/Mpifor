# TinyASR Offline Speech Setup (`aarch64-linux-android` + Silero VAD)

Mpifor ships with a complete Kotlin/JNI bridge (`com.bekode.app.asr.TinyAsrNative`, `TinyAsrEngine`, `TinyAsrPackManager`) that compiles cleanly **even without the native library or model files present**.

## 1. Native Library Placement
Place compiled binaries for `aarch64-linux-android` (and optional `x86_64` emulator testing) at:
```
app/src/main/jniLibs/arm64-v8a/libtinyasr.so
app/src/main/jniLibs/x86_64/libtinyasr.so
```
If linking statically from `libtinyasr.a` using CMake/NDK, place your archive and JNI glue at:
```
app/src/main/cpp/tinyasr/libtinyasr.a
app/src/main/cpp/tinyasr/tinyasr_jni.cpp
app/src/main/cpp/tinyasr/CMakeLists.txt
```
Required JNI exports for `com.bekode.app.asr.TinyAsrNative`:
- `nativeInit(String modelPath, String vadPath, String lidPath, boolean useTinyLid, float vadThreshold): Long`
- `nativeTranscribePcm16(long handle, short[] pcm16Mono16k, int sampleCount, String languageHint): String` (returns JSON matching `TranscriptResult`)
- `nativeRelease(long handle)`

## 2. Offline Language Pack Models (`*.tzf`)
At runtime, Mpifor looks for model files inside app-private storage (never requires `MANAGE_EXTERNAL_STORAGE`):
```
<context.filesDir>/tinyasr/
├── tinyasr_ru.tzf        (~35 MB, Russian)
├── tinyasr_en.tzf        (~30 MB, English)
├── tinyasr_uz.tzf        (~32 MB, Uzbek)
├── silero_vad.tzf        (Silero VAD silence detection)
└── tinylid.tzf           (optional automatic language detection)
```
Users can also import any `*.tzf` pack directly from **Settings → TinyASR Offline Speech**.

## 3. Memory Guarantee (4 GB RAM Budget)
- `TinyAsrEngine` uses a `Mutex` so **at most ONE model (~30–46 MB)** is resident in memory.
- Audio is decoded from MP4/M4A/WAV via `MediaExtractor` + `MediaCodec` in streaming 16 kHz mono PCM chunks.
- `nativeRelease(handle)` is invoked in a `finally` block immediately after transcription finishes.
