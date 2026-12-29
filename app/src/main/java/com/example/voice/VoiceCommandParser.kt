package com.example.voice

import com.example.model.DriveMoodMode
import com.example.model.VoiceLocaleMode
import com.example.util.NavPresetKind
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class VoiceSearchType {
    ANY,
    ARTIST,
    ALBUM,
    FOLDER,
    TITLE
}

sealed class ParsedVoiceCommand(open val language: String) {
    data class PlayResume(override val language: String) : ParsedVoiceCommand(language)
    data class PauseStop(override val language: String) : ParsedVoiceCommand(language)
    data class NextTrack(override val language: String) : ParsedVoiceCommand(language)
    data class PreviousTrack(override val language: String) : ParsedVoiceCommand(language)
    data class VolumeUp(override val language: String) : ParsedVoiceCommand(language)
    data class VolumeDown(override val language: String) : ParsedVoiceCommand(language)
    data class Mute(override val language: String) : ParsedVoiceCommand(language)
    data class Unmute(override val language: String) : ParsedVoiceCommand(language)
    data class SetVolumePercent(val percent: Int, override val language: String) : ParsedVoiceCommand(language)
    data class ToggleShuffle(override val language: String) : ParsedVoiceCommand(language)
    data class CycleRepeat(override val language: String) : ParsedVoiceCommand(language)
    data class SearchAndPlay(
        val rawQuery: String,
        val normalizedQuery: String,
        val searchType: VoiceSearchType,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class NavigateDestination(
        val query: String,
        val presetKind: NavPresetKind,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class SwitchDriveMood(
        val mood: DriveMoodMode,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class ToggleNightMode(
        val dark: Boolean,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class ToggleRaveCave(
        val enable: Boolean,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class MultiCommand(
        val commands: List<ParsedVoiceCommand>,
        override val language: String
    ) : ParsedVoiceCommand(language)

    data class Unknown(val rawText: String, override val language: String) : ParsedVoiceCommand(language)
}

data class LocalAudioMetadata(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val folderName: String = ""
)

data class FuzzyMatchResult(
    val matchedType: VoiceSearchType,
    val matchedLabel: String,
    val items: List<LocalAudioMetadata>,
    val score: Float
)

/**
 * Bilingual (Colombian Spanish es-CO + US English en-US) voice command parser, diacritic normalizer,
 * Magic Earth navigation & Drive Mood parser, compound command splitter, and fuzzy matcher.
 */
object VoiceCommandParser {

    const val FUZZY_MATCH_THRESHOLD = 0.70f

    private val PLAY_PHRASES = setOf(
        "play", "resume", "reproducir", "reproduce", "continua", "continuar",
        "pon musica", "pon la musica", "dale play", "ponle play", "play music", "reanudar"
    )

    private val PAUSE_PHRASES = setOf(
        "pause", "stop", "pausa", "pausar", "detener", "deten", "para",
        "para la musica", "silencio", "pausa musica", "pause music", "stop music",
        "posa", "pawsa", "paw sa", "pousa"
    )

    private val NEXT_PHRASES = setOf(
        "next", "skip", "next song", "next track", "siguiente", "proxima",
        "siguiente cancion", "cambia", "cambia de cancion", "pasa", "pasala", "adelante",
        "sigiente", "see gee en te", "seegiente"
    )

    private val PREVIOUS_PHRASES = setOf(
        "previous", "back", "last song", "previous song", "anterior", "atras",
        "devuelve", "devuelvela", "cancion anterior", "regresa", "an terior"
    )

    private val VOL_UP_PHRASES = setOf(
        "volume up", "louder", "turn it up", "sube", "sube el volumen",
        "mas duro", "subele", "mas volumen", "subir volumen", "soo bay", "soobay", "sube volumen"
    )

    private val VOL_DOWN_PHRASES = setOf(
        "volume down", "quieter", "turn it down", "baja", "baja el volumen",
        "mas pasito", "bajale", "menos volumen", "bajar volumen", "baha", "ba ha", "baja volumen"
    )

    private val MUTE_PHRASES = setOf(
        "mute", "silenciar", "calla", "callate", "sin sonido", "quitar volumen"
    )

    private val UNMUTE_PHRASES = setOf(
        "unmute", "activar sonido", "con sonido", "quita silencio"
    )

    private val SHUFFLE_PHRASES = setOf(
        "shuffle", "toggle shuffle", "aleatorio", "modo aleatorio", "mezclar", "revolver",
        "aleatorio mode"
    )

    private val REPEAT_PHRASES = setOf(
        "repeat", "cycle repeat", "repetir", "modo repetir", "bucle"
    )

    private val SPANISH_HINTS = setOf(
        "pon", "ponme", "reproduce", "reproducir", "busca", "quiero", "escuchar",
        "carpeta", "cancion", "musica", "siguiente", "sigiente", "proxima", "anterior",
        "pausa", "posa", "pawsa", "pausar", "detener", "para", "silencio", "silenciar", "sonido",
        "sube", "subele", "soobay", "baja", "bajale", "baha", "volumen", "ciento", "mas", "duro",
        "pasito", "aleatorio", "mezclar", "repetir", "devuelve", "cambia",
        "atras", "artista", "disco", "de", "al", "llevame", "casa", "trabajo",
        "gasolina", "parqueadero", "parqueo", "modo", "noche", "dia", "abre"
    )

    private val SEARCH_PREFIXES = listOf(
        "quiero escuchar ",
        "ponme la cancion ",
        "reproduce la cancion ",
        "pon la cancion ",
        "play the song ",
        "play song ",
        "play track ",
        "search for ",
        "reproduce ",
        "ponme ",
        "busca ",
        "search ",
        "find ",
        "play ",
        "pon "
    )

    private val NAV_PREFIXES = listOf(
        "llevame a ",
        "llevame al ",
        "navega a ",
        "navegar a ",
        "ruta a ",
        "ir a ",
        "navigate to ",
        "drive to ",
        "directions to ",
        "take me to ",
        "go to "
    )

    fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
        val noDiacritics = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noDiacritics
            .lowercase(Locale.US)
            .replace(Regex("\\b(feat\\.?|ft\\.?|featuring|con)\\b.*"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun detectLanguage(rawText: String, localeMode: VoiceLocaleMode = VoiceLocaleMode.AUTO_BILINGUAL): String {
        if (localeMode == VoiceLocaleMode.SPANISH_CO) return "es"
        if (localeMode == VoiceLocaleMode.ENGLISH_US) return "en"
        val hasAccents = rawText.any { it in "áéíóúüñÁÉÍÓÚÜÑ¿¡" }
        if (hasAccents) return "es"
        val norm = normalizeText(rawText)
        val words = norm.split(" ")
        val esHits = words.count { it in SPANISH_HINTS }
        return if (esHits > 0) "es" else "en"
    }

    fun parse(
        rawTranscript: String,
        localeMode: VoiceLocaleMode = VoiceLocaleMode.AUTO_BILINGUAL
    ): ParsedVoiceCommand {
        val norm = normalizeText(rawTranscript)
        val lang = detectLanguage(rawTranscript, localeMode)

        if (norm.isBlank()) {
            return ParsedVoiceCommand.Unknown(rawTranscript, lang)
        }

        // Check multi-command chaining ("Pon Feid y sube el volumen", "Pause and open Magic Earth")
        val segments = norm.split(Regex("\\s+(?:y|and|luego|then)\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (segments.size in 2..3) {
            val parsedSegments = segments.map { seg ->
                val segLang = detectLanguage(seg, localeMode)
                parseSingle(rawSegment = seg, norm = seg, lang = segLang, allowImplicitSearch = false)
            }
            if (parsedSegments.all { it !is ParsedVoiceCommand.Unknown }) {
                return ParsedVoiceCommand.MultiCommand(parsedSegments, lang)
            }
        }

        return parseSingle(
            rawSegment = rawTranscript.trim(),
            norm = norm,
            lang = lang,
            allowImplicitSearch = true
        )
    }

    private fun parseSingle(
        rawSegment: String,
        norm: String,
        lang: String,
        allowImplicitSearch: Boolean
    ): ParsedVoiceCommand {
        // 1. Magic Earth Navigation & Colombian POIs
        when (norm) {
            "llevame a casa", "ir a casa", "a casa", "go home", "drive home", "navigate home", "take me home" ->
                return ParsedVoiceCommand.NavigateDestination("Casa", NavPresetKind.HOME, lang)
            "llevame al trabajo", "ir al trabajo", "al trabajo", "drive to work", "go to work", "navigate to work" ->
                return ParsedVoiceCommand.NavigateDestination("Trabajo", NavPresetKind.WORK, lang)
            "volver al parqueo", "donde parquee", "mi carro", "find my car", "parking pin", "back to car" ->
                return ParsedVoiceCommand.NavigateDestination("Parqueo Spark GT", NavPresetKind.PARKING_PIN, lang)
            "busca gasolina", "busca gasolinera", "busca una gasolinera", "gasolina", "gasolinera", "estacion de servicio", "terpel", "gas station", "find gas", "find a gas station" ->
                return ParsedVoiceCommand.NavigateDestination("Estacion de gasolina", NavPresetKind.GAS_STATION, lang)
            "busca parqueadero", "parqueadero", "parking", "find parking" ->
                return ParsedVoiceCommand.NavigateDestination("Parqueadero", NavPresetKind.PARKING_LOT, lang)
            "busca cafe", "quiero cafe", "find coffee", "coffee shop" ->
                return ParsedVoiceCommand.NavigateDestination("Cafe", NavPresetKind.COFFEE, lang)
            "abre magic earth", "magic earth", "abre mapas", "open magic earth", "open maps" ->
                return ParsedVoiceCommand.NavigateDestination("", NavPresetKind.OPEN_MAPS, lang)
        }

        for (prefix in NAV_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val dest = norm.removePrefix(prefix).trim()
                if (dest.isNotBlank()) {
                    val preset = when (dest) {
                        "casa", "home" -> NavPresetKind.HOME
                        "trabajo", "oficina", "work", "office" -> NavPresetKind.WORK
                        "gasolina", "gas", "gas station" -> NavPresetKind.GAS_STATION
                        "parqueadero", "parking" -> NavPresetKind.PARKING_LOT
                        else -> NavPresetKind.FREE_QUERY
                    }
                    return ParsedVoiceCommand.NavigateDestination(dest, preset, lang)
                }
            }
        }

        // 2. Drive Mood, Night/Day Theme & Rave Cave
        when {
            norm in setOf("modo sport", "sport mode", "modo deportivo", "sport gt") ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.SPORT_GT, lang)
            norm in setOf("modo eco", "eco mode", "modo zen") ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.ECO, lang)
            norm in setOf("modo ciudad", "city mode", "modo city") ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.CITY, lang)
            norm in setOf("modo noche", "night mode", "modo oscuro", "dark mode") ->
                return ParsedVoiceCommand.ToggleNightMode(dark = true, language = lang)
            norm in setOf("modo dia", "day mode", "modo claro", "light mode") ->
                return ParsedVoiceCommand.ToggleNightMode(dark = false, language = lang)
            norm in setOf("modo rave", "rave mode", "rave cave", "light show", "modo fiesta") ->
                return ParsedVoiceCommand.ToggleRaveCave(enable = true, language = lang)
            norm in setOf("salir de rave", "exit rave", "cerrar rave", "stop light show") ->
                return ParsedVoiceCommand.ToggleRaveCave(enable = false, language = lang)
        }

        // 3. Fixed media control phrases
        when {
            norm in PLAY_PHRASES -> return ParsedVoiceCommand.PlayResume(lang)
            norm in PAUSE_PHRASES -> return ParsedVoiceCommand.PauseStop(lang)
            norm in NEXT_PHRASES -> return ParsedVoiceCommand.NextTrack(lang)
            norm in PREVIOUS_PHRASES -> return ParsedVoiceCommand.PreviousTrack(lang)
            norm in VOL_UP_PHRASES -> return ParsedVoiceCommand.VolumeUp(lang)
            norm in VOL_DOWN_PHRASES -> return ParsedVoiceCommand.VolumeDown(lang)
            norm in MUTE_PHRASES -> return ParsedVoiceCommand.Mute(lang)
            norm in UNMUTE_PHRASES -> return ParsedVoiceCommand.Unmute(lang)
            norm in SHUFFLE_PHRASES -> return ParsedVoiceCommand.ToggleShuffle(lang)
            norm in REPEAT_PHRASES -> return ParsedVoiceCommand.CycleRepeat(lang)
        }

        // 4. Explicit percentage volume command ("volume 40", "volumen al 65")
        val volPercentMatch = Regex("^(?:set )?(?:volume|volumen)(?: to| al| a)? (\\d{1,3})(?: percent| por ciento)?$").find(norm)
        if (volPercentMatch != null) {
            val pct = volPercentMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
            if (pct != null) {
                return ParsedVoiceCommand.SetVolumePercent(pct, lang)
            }
        }

        // 5. Partial containment guards for noisy car cabin STT
        if (norm.contains("siguiente") || norm.contains("sigiente") || norm.contains("next song") || norm.contains("proxima cancion")) {
            return ParsedVoiceCommand.NextTrack(lang)
        }
        if (norm.contains("anterior") || norm.contains("previous song")) {
            return ParsedVoiceCommand.PreviousTrack(lang)
        }
        if (norm.startsWith("pausa") || norm.startsWith("pause") || norm == "para la musica" || norm == "posa") {
            return ParsedVoiceCommand.PauseStop(lang)
        }
        if (norm.contains("subele") || norm.contains("mas duro") || norm.contains("volume up")) {
            return ParsedVoiceCommand.VolumeUp(lang)
        }
        if (norm.contains("bajale") || norm.contains("mas pasito") || norm.contains("volume down")) {
            return ParsedVoiceCommand.VolumeDown(lang)
        }
        if (norm.contains("aleatorio") || norm.contains("shuffle")) {
            return ParsedVoiceCommand.ToggleShuffle(lang)
        }

        // 6. Search & Play extraction (strip command prefixes and detect folder/artist hints)
        var remainder = norm
        var hadExplicitPrefix = false
        for (prefix in SEARCH_PREFIXES) {
            if (remainder.startsWith(prefix)) {
                remainder = remainder.removePrefix(prefix).trim()
                hadExplicitPrefix = true
                break
            }
        }

        if (!allowImplicitSearch && !hadExplicitPrefix) {
            return ParsedVoiceCommand.Unknown(rawSegment, lang)
        }

        var searchType = VoiceSearchType.ANY
        when {
            remainder.startsWith("carpeta ") -> {
                searchType = VoiceSearchType.FOLDER
                remainder = remainder.removePrefix("carpeta ").trim()
            }
            remainder.startsWith("folder ") -> {
                searchType = VoiceSearchType.FOLDER
                remainder = remainder.removePrefix("folder ").trim()
            }
            remainder.startsWith("artista ") -> {
                searchType = VoiceSearchType.ARTIST
                remainder = remainder.removePrefix("artista ").trim()
            }
            remainder.startsWith("artist ") -> {
                searchType = VoiceSearchType.ARTIST
                remainder = remainder.removePrefix("artist ").trim()
            }
            remainder.startsWith("album ") || remainder.startsWith("disco ") -> {
                searchType = VoiceSearchType.ALBUM
                remainder = remainder.removePrefix("album ").removePrefix("disco ").trim()
            }
            remainder.startsWith("musica de ") || remainder.startsWith("songs by ") -> {
                searchType = VoiceSearchType.ARTIST
                remainder = remainder.removePrefix("musica de ").removePrefix("songs by ").trim()
            }
        }

        if (remainder.isBlank()) {
            return ParsedVoiceCommand.Unknown(rawSegment, lang)
        }

        return ParsedVoiceCommand.SearchAndPlay(
            rawQuery = rawSegment,
            normalizedQuery = remainder,
            searchType = searchType,
            language = lang
        )
    }

    /**
     * Combines Levenshtein similarity, token overlap, and bilingual ES/EN phonetic skeleton matching
     * so English/Spanish STT quirks (e.g., "fate" -> "Feid", "carol ji" -> "Karol G") match cleanly.
     */
    fun similarityScore(aRaw: String, bRaw: String): Float {
        val a = normalizeText(aRaw)
        val b = normalizeText(bRaw)
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        if (b.contains(a) || a.contains(b)) {
            val minLen = min(a.length, b.length).toFloat()
            val maxLen = max(a.length, b.length).toFloat()
            val containScore = 0.78f + 0.22f * (minLen / maxLen)
            return containScore.coerceIn(0f, 1f)
        }

        val levDist = levenshtein(a, b)
        val maxLen = max(a.length, b.length).coerceAtLeast(1)
        val levSim = 1f - (levDist.toFloat() / maxLen.toFloat())

        val tokensA = a.split(" ").filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotEmpty() }.toSet()
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size.coerceAtLeast(1)
        val jaccard = intersection.toFloat() / union.toFloat()

        val phonA = phoneticKey(a)
        val phonB = phoneticKey(b)
        val phonMax = max(phonA.length, phonB.length).coerceAtLeast(1)
        val phonSim = if (phonA.isNotEmpty() && phonB.isNotEmpty()) {
            val rawPhonSim = 1f - (levenshtein(phonA, phonB).toFloat() / phonMax.toFloat())
            rawPhonSim * 0.94f
        } else {
            0f
        }

        return max(max(levSim, jaccard), phonSim)
    }

    private fun phoneticKey(norm: String): String {
        return norm
            .replace(Regex("\\b(\\w+)ate\\b"), "$1eit")
            .replace(Regex("\\b(\\w+)ade\\b"), "$1eid")
            .replace("ph", "f")
            .replace("qu", "k")
            .replace("ll", "y")
            .replace("gi", "ji")
            .replace("ge", "je")
            .replace("ji", "j")
            .replace(Regex("\\bg\\b"), "j")
            .replace("c", "k")
            .replace("z", "s")
            .replace("v", "b")
            .replace("h", "")
            .replace("ei", "ei")
            .replace("ey", "ei")
            .replace("d", "t")
            .replace(Regex("(.)\\1+"), "$1")
            .trim()
    }

    fun findBestLocalMatch(
        query: String,
        preferredType: VoiceSearchType,
        library: List<LocalAudioMetadata>
    ): FuzzyMatchResult? {
        val q = normalizeText(query)
        if (q.isEmpty() || library.isEmpty()) return null

        if (preferredType == VoiceSearchType.ANY || preferredType == VoiceSearchType.ARTIST) {
            val artists = library.groupBy { it.artist }.filterKeys { it.isNotBlank() }
            val bestArtist = artists.entries
                .map { (artist, tracks) -> artist to similarityScore(q, artist) to tracks }
                .maxByOrNull { it.first.second }
            if (bestArtist != null && bestArtist.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(
                    matchedType = VoiceSearchType.ARTIST,
                    matchedLabel = bestArtist.first.first,
                    items = bestArtist.second,
                    score = bestArtist.first.second
                )
            }
        }

        if (preferredType == VoiceSearchType.ANY || preferredType == VoiceSearchType.FOLDER) {
            val folders = library.groupBy { it.folderName }.filterKeys { it.isNotBlank() }
            val bestFolder = folders.entries
                .map { (folder, tracks) -> folder to similarityScore(q, folder) to tracks }
                .maxByOrNull { it.first.second }
            if (bestFolder != null && bestFolder.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(
                    matchedType = VoiceSearchType.FOLDER,
                    matchedLabel = bestFolder.first.first,
                    items = bestFolder.second,
                    score = bestFolder.first.second
                )
            }
        }

        if (preferredType == VoiceSearchType.ANY || preferredType == VoiceSearchType.ALBUM) {
            val albums = library.groupBy { it.album }.filterKeys { it.isNotBlank() }
            val bestAlbum = albums.entries
                .map { (album, tracks) -> album to similarityScore(q, album) to tracks }
                .maxByOrNull { it.first.second }
            if (bestAlbum != null && bestAlbum.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(
                    matchedType = VoiceSearchType.ALBUM,
                    matchedLabel = bestAlbum.first.first,
                    items = bestAlbum.second,
                    score = bestAlbum.first.second
                )
            }
        }

        val bestTrack = library
            .map { track -> track to similarityScore(q, track.title) }
            .maxByOrNull { it.second }
        if (bestTrack != null && bestTrack.second >= FUZZY_MATCH_THRESHOLD) {
            return FuzzyMatchResult(
                matchedType = VoiceSearchType.TITLE,
                matchedLabel = bestTrack.first.title,
                items = listOf(bestTrack.first),
                score = bestTrack.second
            )
        }

        return null
    }

    private fun levenshtein(lhs: String, rhs: String): Int {
        val m = lhs.length
        val n = rhs.length
        if (m == 0) return n
        if (n == 0) return m
        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (lhs[i - 1] == rhs[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[n]
    }
}
