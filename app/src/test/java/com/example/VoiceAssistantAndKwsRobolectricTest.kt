package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.model.DriveMoodMode
import com.example.model.VoiceAssistantState
import com.example.model.VoiceLocaleMode
import com.example.service.AudioStreamTarget
import com.example.service.DashBeatBridge
import com.example.service.WakeWordService
import com.example.util.NavPresetKind
import com.example.voice.KwsAssetHelper
import com.example.voice.LocalAudioMetadata
import com.example.voice.ParsedVoiceCommand
import com.example.voice.VoiceAssistantBus
import com.example.voice.VoiceCommandParser
import com.example.voice.VoiceSearchType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VoiceAssistantAndKwsRobolectricTest {

    @Test
    fun `bundled kws and stt assets exist and every token in keywords_txt and stt_hotwords_txt is in tokens_txt`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assetFiles = context.assets.list("kws")?.toSet() ?: emptySet()

        assertTrue(KwsAssetHelper.ENCODER_FILE in assetFiles)
        assertTrue(KwsAssetHelper.DECODER_FILE in assetFiles)
        assertTrue(KwsAssetHelper.JOINER_FILE in assetFiles)
        assertTrue(KwsAssetHelper.TOKENS_FILE in assetFiles)
        assertTrue(KwsAssetHelper.KEYWORDS_FILE in assetFiles)
        assertTrue(KwsAssetHelper.STT_HOTWORDS_FILE in assetFiles)

        val validTokens = context.assets.open("kws/tokens.txt")
            .bufferedReader().readLines()
            .mapNotNull { it.trim().split(Regex("\\s+")).firstOrNull() }
            .toSet()

        val kwLines = context.assets.open("kws/keywords.txt")
            .bufferedReader().readLines()
            .filter { it.isNotBlank() }

        assertTrue("keywords.txt must define multiple phonetic variants", kwLines.size >= 15)

        val tagsFound = mutableSetOf<String>()
        kwLines.forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            var hasBoost = false
            var hasThreshold = false
            var hasTag = false
            parts.forEach { tok ->
                when {
                    tok.startsWith(":") -> hasBoost = true
                    tok.startsWith("#") -> hasThreshold = true
                    tok.startsWith("@") -> {
                        hasTag = true
                        tagsFound += tok
                    }
                    else -> assertTrue("OOV token '$tok' in line: $line", tok in validTokens)
                }
            }
            assertTrue("Missing boost :1.5 in line: $line", hasBoost)
            assertTrue("Missing threshold #0.22 in line: $line", hasThreshold)
            assertTrue("Missing @TAG in line: $line", hasTag)
        }

        assertTrue("@HEY_CARRO" in tagsFound)
        assertTrue("@HEY_COLE" in tagsFound)
        assertTrue("@OK_SPARK" in tagsFound)

        val hotwordLines = context.assets.open("kws/stt_hotwords.txt")
            .bufferedReader().readLines()
            .filter { it.isNotBlank() }
        assertTrue("stt_hotwords.txt must include bilingual command hotwords", hotwordLines.size >= 25)
        hotwordLines.forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            var hasScore = false
            parts.forEach { tok ->
                if (tok.startsWith(":")) {
                    hasScore = true
                } else {
                    assertTrue("OOV STT hotword token '$tok' in line: $line", tok in validTokens)
                }
            }
            assertTrue("Missing hotword boost score in line: $line", hasScore)
        }
    }

    @Test
    fun `sherpa onnx online recognizer config reuses zipformer2 kws weights with 2 threads and 1_5s endpoint`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val paths = KwsAssetHelper.ensureModelFiles(context, 0.24f)

        assertTrue(File(paths.encoderPath).exists())
        assertTrue(File(paths.tokensPath).exists())
        assertTrue(File(paths.sttHotwordsPath).exists())

        val hotwordCfg = WakeWordService.buildOnlineRecognizerConfig(paths, useHotwords = true)
        assertEquals(16_000, hotwordCfg.featConfig.sampleRate)
        assertEquals(80, hotwordCfg.featConfig.featureDim)
        assertEquals("zipformer2", hotwordCfg.modelConfig.modelType)
        assertEquals(2, hotwordCfg.modelConfig.numThreads)
        assertEquals(paths.encoderPath, hotwordCfg.modelConfig.transducer.encoder)
        assertTrue(hotwordCfg.enableEndpoint)
        assertEquals(1.5f, hotwordCfg.endpointConfig.rule2.minTrailingSilence, 0.01f)
        assertEquals(6.0f, hotwordCfg.endpointConfig.rule3.minUtteranceLength, 0.01f)
        assertEquals("modified_beam_search", hotwordCfg.decodingMethod)
        assertEquals(paths.sttHotwordsPath, hotwordCfg.hotwordsFile)

        val fallbackCfg = WakeWordService.buildOnlineRecognizerConfig(paths, useHotwords = false)
        assertEquals("greedy_search", fallbackCfg.decodingMethod)
        assertEquals("", fallbackCfg.hotwordsFile)

        // Ensure all instant PCM switch targets exist
        assertFalse(AudioStreamTarget.entries.isEmpty())
        assertTrue(AudioStreamTarget.MUTED_HAL_WARM in AudioStreamTarget.entries)
    }

    @Test
    fun `kws threshold writer updates threshold cleanly within 0_15 to 0_35`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = KwsAssetHelper.writeKeywordsWithThreshold(context, 0.31f)
        val lines = file.readLines().filter { it.isNotBlank() }
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.contains("#0.31") && it.contains(":1.5") })

        assertEquals("@HEY_CARRO", KwsAssetHelper.normalizeWakeTag("HEY_CARRO"))
        assertEquals("@HEY_COLE", KwsAssetHelper.normalizeWakeTag("@HEY_COLE"))
        assertEquals("@OK_SPARK", KwsAssetHelper.normalizeWakeTag("OK_SPARK"))
    }

    @Test
    fun `bilingual voice parser handles fixed controls phonetic spanish and strips search prefixes`() {
        val nextEs = VoiceCommandParser.parse("Siguiente canción", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(nextEs is ParsedVoiceCommand.NextTrack)
        assertEquals("es", nextEs.language)

        val pauseEn = VoiceCommandParser.parse("Pause music", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(pauseEn is ParsedVoiceCommand.PauseStop)
        assertEquals("en", pauseEn.language)

        val phoneticPause = VoiceCommandParser.parse("PAWSA", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(phoneticPause is ParsedVoiceCommand.PauseStop)
        assertEquals("es", phoneticPause.language)

        val phoneticNext = VoiceCommandParser.parse("SIGIENTE", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(phoneticNext is ParsedVoiceCommand.NextTrack)
        assertEquals("es", phoneticNext.language)

        val volUp = VoiceCommandParser.parse("Súbele al volumen", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(volUp is ParsedVoiceCommand.VolumeUp)

        val volPct = VoiceCommandParser.parse("Volumen al 45 por ciento", VoiceLocaleMode.AUTO_BILINGUAL)
        assertEquals(ParsedVoiceCommand.SetVolumePercent(45, "es"), volPct)

        val searchArtist = VoiceCommandParser.parse("Ponme música de Feid", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(searchArtist is ParsedVoiceCommand.SearchAndPlay)
        val sa = searchArtist as ParsedVoiceCommand.SearchAndPlay
        assertEquals("feid", sa.normalizedQuery)
        assertEquals("es", sa.language)

        val searchFolder = VoiceCommandParser.parse("Play folder salsa brava", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(searchFolder is ParsedVoiceCommand.SearchAndPlay)
        val sf = searchFolder as ParsedVoiceCommand.SearchAndPlay
        assertEquals(VoiceSearchType.FOLDER, sf.searchType)
        assertEquals("salsa brava", sf.normalizedQuery)
        assertEquals("en", sf.language)
    }

    @Test
    fun `fuzzy matcher resolves phonetic STT variants for artists and folders and returns null on no match`() {
        val library = listOf(
            LocalAudioMetadata("1", "Luna", "Feid", "Ferxxocalipsis", "Reggaeton 2024"),
            LocalAudioMetadata("2", "Provenza", "Karol G", "Mañana Será Bonito", "Favoritas"),
            LocalAudioMetadata("3", "Rebelión", "Joe Arroyo", "Salsa Clásica", "Salsa Brava")
        )

        val feidMatch = VoiceCommandParser.findBestLocalMatch("fate", VoiceSearchType.ANY, library)
        assertNotNull(feidMatch)
        assertEquals(VoiceSearchType.ARTIST, feidMatch?.matchedType)
        assertEquals("Feid", feidMatch?.matchedLabel)

        val karolMatch = VoiceCommandParser.findBestLocalMatch("carol ji", VoiceSearchType.ANY, library)
        assertNotNull(karolMatch)
        assertEquals("Karol G", karolMatch?.matchedLabel)

        val folderMatch = VoiceCommandParser.findBestLocalMatch("salsa brava", VoiceSearchType.FOLDER, library)
        assertNotNull(folderMatch)
        assertEquals(VoiceSearchType.FOLDER, folderMatch?.matchedType)

        val missing = VoiceCommandParser.findBestLocalMatch("metallica symphony", VoiceSearchType.ANY, library)
        assertNull(missing)
    }

    @Test
    fun `dashbeat bridge builds volume duck search intents and receives command results`() = runBlocking {
        val searchIntent = DashBeatBridge.buildCommandIntent(DashBeatBridge.CMD_SEARCH_AND_PLAY) {
            putExtra("request_id", "req-99")
            putExtra("search_query", "pon Feid")
            putExtra("normalized_query", "feid")
            putExtra("search_type", "ARTIST")
            putExtra("language", "es")
        }
        assertEquals(DashBeatBridge.ACTION_MUSIC_COMMAND, searchIntent.action)
        assertEquals(DashBeatBridge.DASHBEAT_PACKAGE, searchIntent.`package`)
        assertEquals(DashBeatBridge.CMD_SEARCH_AND_PLAY, searchIntent.getStringExtra("command"))
        assertEquals("feid", searchIntent.getStringExtra("normalized_query"))

        val volIntent = DashBeatBridge.buildCommandIntent(DashBeatBridge.CMD_SET_VOLUME) {
            putExtra("volume_level", 0.35f)
        }
        assertEquals(0.35f, volIntent.getFloatExtra("volume_level", -1f), 0.001f)

        var receivedSuccess = false
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            val res = DashBeatBridge.commandResults.first { it.requestId == "req-99" }
            receivedSuccess = res.success && res.matchedArtist == "Feid"
        }

        val resultIntent = Intent(DashBeatBridge.ACTION_MUSIC_COMMAND_RESULT).apply {
            putExtra("request_id", "req-99")
            putExtra("success", true)
            putExtra("matched_type", "ARTIST")
            putExtra("matched_title", "Luna")
            putExtra("matched_artist", "Feid")
            putExtra("queued_count", 14)
        }
        DashBeatBridge.onReceiveCommandResultIntent(resultIntent)
        kotlinx.coroutines.withTimeout(3000L) { job.join() }
        assertTrue(receivedSuccess)
    }

    @Test
    fun `native probe quarantine trips if probe was left armed and clears cleanly on retry`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val key = KwsAssetHelper.engineAbiKey("KWS")

        KwsAssetHelper.clearQuarantine(context)
        assertFalse(KwsAssetHelper.isEngineQuarantined(context, key))

        // Simulating a native SIGABRT while probe is armed (disarm was never called)
        KwsAssetHelper.armNativeProbe(context, key)
        assertTrue(KwsAssetHelper.isEngineQuarantined(context, key))

        KwsAssetHelper.clearQuarantine(context)
        assertFalse(KwsAssetHelper.isEngineQuarantined(context, key))

        // Normal armed -> disarmed flow must NOT quarantine
        KwsAssetHelper.armNativeProbe(context, key)
        KwsAssetHelper.disarmNativeProbe(context)
        assertFalse(KwsAssetHelper.isEngineQuarantined(context, key))
    }

    @Test
    fun `WakeWordService startOrResume safely gates on missing RECORD_AUDIO permission without throwing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // By default Robolectric does not hold RECORD_AUDIO permission unless explicitly granted
        WakeWordService.startOrResume(context, 0.22f)
        assertEquals(VoiceAssistantState.PERMISSION_REQUIRED, VoiceAssistantBus.uiState.value.state)
        assertFalse(VoiceAssistantBus.uiState.value.hasMicPermission)
    }

    @Test
    fun `bilingual parser supports Magic Earth navigation, Drive Moods, Rave Cave, and multi-command without breaking artist names`() {
        val navHome = VoiceCommandParser.parse("Llévame a casa", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(navHome is ParsedVoiceCommand.NavigateDestination)
        assertEquals(NavPresetKind.HOME, (navHome as ParsedVoiceCommand.NavigateDestination).presetKind)

        val navGas = VoiceCommandParser.parse("Busca una gasolinera", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(navGas is ParsedVoiceCommand.NavigateDestination)
        assertEquals(NavPresetKind.GAS_STATION, (navGas as ParsedVoiceCommand.NavigateDestination).presetKind)

        val sportMood = VoiceCommandParser.parse("Modo Sport", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(sportMood is ParsedVoiceCommand.SwitchDriveMood)
        assertEquals(DriveMoodMode.SPORT_GT, (sportMood as ParsedVoiceCommand.SwitchDriveMood).mood)

        val multi = VoiceCommandParser.parse("Siguiente canción y sube volumen", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(multi is ParsedVoiceCommand.MultiCommand)
        assertEquals(2, (multi as ParsedVoiceCommand.MultiCommand).commands.size)

        // Must NOT falsely split artist/genre containing "y"
        val singleSongWithAnd = VoiceCommandParser.parse("Pon Salsa y Timba", VoiceLocaleMode.AUTO_BILINGUAL)
        assertTrue(singleSongWithAnd is ParsedVoiceCommand.SearchAndPlay)
        assertEquals("salsa y timba", (singleSongWithAnd as ParsedVoiceCommand.SearchAndPlay).normalizedQuery)
    }
}
