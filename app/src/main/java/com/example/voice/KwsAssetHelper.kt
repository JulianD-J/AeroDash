package com.example.voice

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class KwsModelPaths(
    val encoderPath: String,
    val decoderPath: String,
    val joinerPath: String,
    val tokensPath: String,
    val bpePath: String,
    val keywordsPath: String,
    val sttHotwordsPath: String
)

/**
 * Extracts bundled int8 Zipformer KWS + OnlineRecognizer STT model assets atomically into filesDir,
 * validates file sizes against truncated writes, and maintains a persistent native SIGABRT
 * circuit-breaker so incompatible emulator CPUs degrade gracefully instead of crash-looping.
 */
object KwsAssetHelper {

    private const val TAG = "KwsAssetHelper"
    private const val ASSET_DIR = "kws"
    private const val PROBE_FILE = "kws_native_probe.lock"
    private const val QUARANTINE_FILE = "kws_native_quarantine.flag"

    const val ENCODER_FILE = "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val DECODER_FILE = "decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val JOINER_FILE = "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val TOKENS_FILE = "tokens.txt"
    const val BPE_FILE = "bpe.model"
    const val KEYWORDS_FILE = "keywords.txt"
    const val STT_HOTWORDS_FILE = "stt_hotwords.txt"

    private val MIN_FILE_SIZES = mapOf(
        ENCODER_FILE to 1_000_000L,
        DECODER_FILE to 100_000L,
        JOINER_FILE to 40_000L,
        TOKENS_FILE to 1_000L,
        BPE_FILE to 1_000L,
        STT_HOTWORDS_FILE to 100L
    )

    private val MODEL_FILES = listOf(
        ENCODER_FILE,
        DECODER_FILE,
        JOINER_FILE,
        TOKENS_FILE,
        BPE_FILE,
        STT_HOTWORDS_FILE
    )

    fun engineAbiKey(engine: String): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        return "${engine}_v2_$abi"
    }

    fun isEngineQuarantined(context: Context, engineKey: String): Boolean {
        val dir = File(context.filesDir, ASSET_DIR)
        val probe = File(dir, PROBE_FILE)
        val quarantine = File(dir, QUARANTINE_FILE)

        // If a previous run died inside C++ while probe was armed, move it to quarantine permanently
        if (probe.exists()) {
            val crashedKey = try {
                probe.readText(Charsets.UTF_8).trim()
            } catch (_: Throwable) {
                ""
            }
            try {
                probe.delete()
            } catch (_: Throwable) {}
            if (crashedKey.isNotEmpty()) {
                val existing = try {
                    if (quarantine.exists()) quarantine.readLines().toMutableSet() else mutableSetOf()
                } catch (_: Throwable) {
                    mutableSetOf()
                }
                existing += crashedKey
                try {
                    dir.mkdirs()
                    quarantine.writeText(existing.joinToString("\n"), Charsets.UTF_8)
                } catch (_: Throwable) {}
            }
        }

        return try {
            quarantine.exists() && quarantine.readLines().any { it.trim() == engineKey }
        } catch (_: Throwable) {
            false
        }
    }

    fun armNativeProbe(context: Context, engineKey: String) {
        try {
            val dir = File(context.filesDir, ASSET_DIR).apply { if (!exists()) mkdirs() }
            val probe = File(dir, PROBE_FILE)
            FileOutputStream(probe).use { fos ->
                fos.write(engineKey.toByteArray(Charsets.UTF_8))
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    fun disarmNativeProbe(context: Context) {
        try {
            File(File(context.filesDir, ASSET_DIR), PROBE_FILE).delete()
        } catch (_: Throwable) {}
    }

    fun clearQuarantine(context: Context) {
        try {
            val dir = File(context.filesDir, ASSET_DIR)
            File(dir, PROBE_FILE).delete()
            File(dir, QUARANTINE_FILE).delete()
        } catch (_: Throwable) {}
    }

    fun ensureModelFiles(context: Context, threshold: Float = 0.22f): KwsModelPaths {
        val outDir = File(context.filesDir, ASSET_DIR).apply {
            if (!exists()) mkdirs()
        }

        MODEL_FILES.forEach { fileName ->
            val targetFile = File(outDir, fileName)
            val minSize = MIN_FILE_SIZES[fileName] ?: 1L
            val forceRefresh = fileName == STT_HOTWORDS_FILE
            if (forceRefresh || !targetFile.exists() || targetFile.length() < minSize) {
                val tmpFile = File(outDir, "$fileName.tmp")
                try {
                    context.assets.open("$ASSET_DIR/$fileName").use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                        }
                    }
                    if (tmpFile.exists() && tmpFile.length() >= minSize) {
                        if (targetFile.exists()) targetFile.delete()
                        if (!tmpFile.renameTo(targetFile)) {
                            tmpFile.copyTo(targetFile, overwrite = true)
                            tmpFile.delete()
                        }
                    } else {
                        tmpFile.delete()
                        Log.w(TAG, "Extracted asset $fileName smaller than expected ($minSize bytes)")
                    }
                } catch (e: Throwable) {
                    try { tmpFile.delete() } catch (_: Throwable) {}
                    Log.e(TAG, "Failed extracting KWS/STT asset $fileName: ${e.message}")
                }
            }
        }

        val keywordsFile = writeKeywordsWithThreshold(context, threshold)
        return KwsModelPaths(
            encoderPath = File(outDir, ENCODER_FILE).absolutePath,
            decoderPath = File(outDir, DECODER_FILE).absolutePath,
            joinerPath = File(outDir, JOINER_FILE).absolutePath,
            tokensPath = File(outDir, TOKENS_FILE).absolutePath,
            bpePath = File(outDir, BPE_FILE).absolutePath,
            keywordsPath = keywordsFile.absolutePath,
            sttHotwordsPath = File(outDir, STT_HOTWORDS_FILE).absolutePath
        )
    }

    fun validateModelFiles(paths: KwsModelPaths): Boolean {
        return File(paths.encoderPath).let { it.exists() && it.length() >= (MIN_FILE_SIZES[ENCODER_FILE] ?: 1L) } &&
            File(paths.decoderPath).let { it.exists() && it.length() >= (MIN_FILE_SIZES[DECODER_FILE] ?: 1L) } &&
            File(paths.joinerPath).let { it.exists() && it.length() >= (MIN_FILE_SIZES[JOINER_FILE] ?: 1L) } &&
            File(paths.tokensPath).let { it.exists() && it.length() >= (MIN_FILE_SIZES[TOKENS_FILE] ?: 1L) } &&
            File(paths.keywordsPath).let { it.exists() && it.length() > 10L }
    }

    fun writeKeywordsWithThreshold(context: Context, threshold: Float): File {
        val clamped = threshold.coerceIn(0.15f, 0.35f)
        val formattedThresh = String.format(Locale.US, "%.2f", clamped)
        val outDir = File(context.filesDir, ASSET_DIR).apply { if (!exists()) mkdirs() }
        val target = File(outDir, KEYWORDS_FILE)
        val tmp = File(outDir, "$KEYWORDS_FILE.tmp")

        val rawLines = try {
            context.assets.open("$ASSET_DIR/$KEYWORDS_FILE").bufferedReader().use { it.readLines() }
        } catch (e: Throwable) {
            Log.e(TAG, "Missing asset keywords.txt: ${e.message}")
            emptyList()
        }

        val updated = rawLines.mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            // Replace existing #0.XX threshold while keeping :1.5 boost and @TAG intact
            trimmed.replace(Regex("#[0-9]+(?:\\.[0-9]+)?"), "#$formattedThresh")
        }

        tmp.writeText(updated.joinToString("\n") + "\n", Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    /**
     * Normalizes sherpa-onnx KeywordSpotterResult.keyword output (e.g. "HEY_CARRO", "@HEY_CARRO",
     * or raw BPE tokens) cleanly to the canonical wake word tag (@HEY_CARRO, @HEY_COLE, @OK_SPARK).
     */
    fun normalizeWakeTag(rawKeyword: String): String {
        val upper = rawKeyword.trim().uppercase(Locale.US)
        if (upper.isEmpty()) return ""
        return when {
            upper.contains("HEY_CARRO") || upper.contains("CARRO") || upper.contains("CARO") -> "@HEY_CARRO"
            upper.contains("HEY_COLE") || upper.contains("COL") || upper.contains("CALL") || upper.contains("COAL") -> "@HEY_COLE"
            upper.contains("OK_SPARK") || upper.contains("SPARK") || upper.contains("SPARC") -> "@OK_SPARK"
            upper.startsWith("@") -> upper
            else -> "@$upper"
        }
    }
}
