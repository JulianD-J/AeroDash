package com.example.voice

import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.CockpitCardType
import com.example.model.CockpitLayoutStyle
import com.example.model.DriveMoodMode
import com.example.model.EqPreset
import com.example.model.GaugeSkin
import com.example.model.GlassStyle
import com.example.model.MotionDirection
import com.example.model.ThemeMode
import com.example.model.VehicleSilhouette
import com.example.model.VoiceLocaleMode
import com.example.model.WallpaperTheme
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

enum class StatusQueryType {
    SPEED, MAX_SPEED, AVG_SPEED, TRIP_DISTANCE, TIME, DATE,
    HEADING, ALTITUDE, SATELLITES, PICO_PLACA, ECO_SCORE, SUNSET,
    RAM, VOLUME, SPEED_LIMIT, SLOPE, PARK_WATCH, VERSION, CURRENT_SONG
}

enum class CockpitUiActionType {
    OPEN_DRAWER, CLOSE_DRAWER,
    OPEN_SETTINGS, CLOSE_SETTINGS,
    OPEN_CARD_EDITOR, CLOSE_CARD_EDITOR,
    OPEN_SPEED_LIMIT_DIALOG,
    OPEN_EQUALIZER, CLOSE_EQUALIZER,
    CLEAN_SCREEN_ON, CLEAN_SCREEN_OFF,
    SAVE_PARKING_PIN, CLEAR_PARKING_PIN,
    CALIBRATE_IMU, RESET_TRIP, CLEAR_PARK_ALERTS,
    TRIM_RAM, CHECK_OTA,
    REFRESH_DASHBEAT, OPEN_DASHBEAT,
    SCALE_UP, SCALE_DOWN, SCALE_RESET,
    SYNC_PASSENGER_OVERRIDE,
    FOCUS_SPEEDOMETER, FOCUS_DYNAMICS, FOCUS_COMPASS, FOCUS_TRIP
}

enum class ToggleSettingKey {
    IMMERSIVE_MODE, HUD_MIRROR, AUTO_BRIGHTNESS, NIGHT_DIMMER,
    TUNNEL_AUTO_DARK, GPS_SMOOTHING, DRIVER_LOCK, SPEED_LIMIT_SOUND,
    SPEED_ADAPTIVE_VOLUME, HIDE_SPARK_ICONS,
    TTS_CONFIRMATION, WAKE_WORD
}

enum class SystemShortcutKind {
    BLUETOOTH_SETTINGS, WIFI_SETTINGS, ANDROID_SETTINGS, PHONE_DIALER
}

sealed class ParsedVoiceCommand(open val language: String) {
    // Playback & Media
    data class PlayResume(override val language: String) : ParsedVoiceCommand(language)
    data class PauseStop(override val language: String) : ParsedVoiceCommand(language)
    data class NextTrack(override val language: String) : ParsedVoiceCommand(language)
    data class PreviousTrack(override val language: String) : ParsedVoiceCommand(language)
    data class RestartTrack(override val language: String) : ParsedVoiceCommand(language)
    data class SeekRelative(val deltaMs: Long, override val language: String) : ParsedVoiceCommand(language)
    data class VolumeUp(override val language: String) : ParsedVoiceCommand(language)
    data class VolumeDown(override val language: String) : ParsedVoiceCommand(language)
    data class Mute(override val language: String) : ParsedVoiceCommand(language)
    data class Unmute(override val language: String) : ParsedVoiceCommand(language)
    data class SetVolumePercent(val percent: Int, override val language: String) : ParsedVoiceCommand(language)
    data class ToggleShuffle(override val language: String) : ParsedVoiceCommand(language)
    data class CycleRepeat(override val language: String) : ParsedVoiceCommand(language)
    data class SetEqPreset(val preset: EqPreset, override val language: String) : ParsedVoiceCommand(language)
    data class SetBassBoost(val strength: Int, override val language: String) : ParsedVoiceCommand(language)
    data class SearchAndPlay(
        val rawQuery: String,
        val normalizedQuery: String,
        val searchType: VoiceSearchType,
        override val language: String
    ) : ParsedVoiceCommand(language)

    // Navigation & Magic Earth POIs
    data class NavigateDestination(
        val query: String,
        val presetKind: NavPresetKind,
        override val language: String
    ) : ParsedVoiceCommand(language)

    // Cockpit Mood, Themes, Silhouettes & Visuals
    data class SwitchDriveMood(val mood: DriveMoodMode, override val language: String) : ParsedVoiceCommand(language)
    data class ToggleNightMode(val dark: Boolean, override val language: String) : ParsedVoiceCommand(language)
    data class SetThemeMode(val mode: ThemeMode, override val language: String) : ParsedVoiceCommand(language)
    data class SetLayoutStyle(val style: CockpitLayoutStyle, override val language: String) : ParsedVoiceCommand(language)
    data class NavigatePage(val targetPage: Int?, val delta: Int, override val language: String) : ParsedVoiceCommand(language)
    data class SetGaugeSkin(val skin: GaugeSkin, override val language: String) : ParsedVoiceCommand(language)
    data class SetGlassStyle(val style: GlassStyle, override val language: String) : ParsedVoiceCommand(language)
    data class SetAccentPreset(val preset: AccentPreset, override val language: String) : ParsedVoiceCommand(language)
    data class SetWallpaper(val theme: WallpaperTheme, override val language: String) : ParsedVoiceCommand(language)
    data class SelectSilhouette(val silhouette: VehicleSilhouette?, val cycleNext: Boolean = false, override val language: String) : ParsedVoiceCommand(language)
    data class ToggleRaveCave(val enable: Boolean, override val language: String) : ParsedVoiceCommand(language)

    // Driving, Safety & Limits
    data class SetSpeedLimit(val limitKmh: Int, override val language: String) : ParsedVoiceCommand(language)
    data class SetDynamicsDirection(val direction: MotionDirection, override val language: String) : ParsedVoiceCommand(language)
    data class ToggleSetting(val key: ToggleSettingKey, val enabled: Boolean, override val language: String) : ParsedVoiceCommand(language)
    data class SetAppLanguage(val appLanguage: AppLanguage, override val language: String) : ParsedVoiceCommand(language)

    // UI Actions & System Telemetry
    data class CockpitAction(val action: CockpitUiActionType, override val language: String) : ParsedVoiceCommand(language)
    data class QueryStatus(val queryType: StatusQueryType, override val language: String) : ParsedVoiceCommand(language)
    data class OpenAppByName(val appQuery: String, override val language: String) : ParsedVoiceCommand(language)
    data class OpenSystemShortcut(val kind: SystemShortcutKind, override val language: String) : ParsedVoiceCommand(language)

    // Help, Control & Compound
    data class ShowHelp(val categoryId: String, val show: Boolean = true, override val language: String) : ParsedVoiceCommand(language)
    data class DisableAssistant(override val language: String) : ParsedVoiceCommand(language)
    data class RepeatLastCommand(override val language: String) : ParsedVoiceCommand(language)
    data class MultiCommand(val commands: List<ParsedVoiceCommand>, override val language: String) : ParsedVoiceCommand(language)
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
 * Bilingual (Spanish-first es-CO + US English en-US) offline voice command parser supporting
 * 220+ instant-executing cockpit, media, Magic Earth POI, telemetry, silhouette, and help commands.
 */
object VoiceCommandParser {

    const val FUZZY_MATCH_THRESHOLD = 0.70f

    private val PLAY_PHRASES = setOf(
        "play", "resume", "reproducir", "reproduce", "continua", "continuar",
        "pon musica", "pon la musica", "reproduce musica", "continuar musica",
        "dale play", "ponle play", "play music", "resume music", "reanudar"
    )
    private val PAUSE_PHRASES = setOf(
        "pause", "stop", "pausa", "pausar", "detener", "deten", "para",
        "para la musica", "detener musica", "pausa musica", "pause music", "stop music",
        "posa", "pawsa", "paw sa", "pousa"
    )
    private val NEXT_PHRASES = setOf(
        "next", "skip", "next song", "next track", "skip track", "siguiente", "proxima",
        "siguiente cancion", "cambia", "cambia de cancion", "pasa", "pasala", "pasa la cancion",
        "adelante", "sigiente", "see gee en te", "seegiente"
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
        "mute", "silenciar", "silencio", "calla", "callate", "sin sonido", "quitar volumen"
    )
    private val UNMUTE_PHRASES = setOf(
        "unmute", "activar sonido", "con sonido", "quita silencio", "quitar silencio"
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
        "pasito", "aleatorio", "mezclar", "repetir", "devuelve", "cambia", "atras",
        "artista", "disco", "de", "al", "llevame", "casa", "trabajo", "gasolina",
        "parqueadero", "parqueo", "modo", "noche", "dia", "abre", "ayuda", "comandos",
        "silueta", "vista", "pagina", "ajustes", "limite", "hora", "fecha", "viaje",
        "velocidad", "memoria", "satelites", "brillo", "espejo", "calibrar", "reiniciar",
        "mostrar", "ocultar", "activar", "desactivar", "ecualizador", "bajos", "color", "fondo",
        "reloj", "cristal", "idioma", "espanol", "ingles", "version", "actualizaciones"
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
        "llevame a ", "llevame al ", "navega a ", "navegar a ", "ruta a ", "ir a ",
        "navigate to ", "drive to ", "directions to ", "take me to ", "go to "
    )

    private val OPEN_APP_PREFIXES = listOf(
        "abre ", "abrir ", "lanza ", "open ", "launch ", "start "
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

    fun detectLanguage(rawText: String, localeMode: VoiceLocaleMode = VoiceLocaleMode.SPANISH_CO): String {
        if (localeMode == VoiceLocaleMode.SPANISH_CO) return "es"
        if (localeMode == VoiceLocaleMode.ENGLISH_US) return "en"
        val hasAccents = rawText.any { it in "áéíóúüñÁÉÍÓÚÜÑ¿¡" }
        if (hasAccents) return "es"
        val norm = normalizeText(rawText)
        val words = norm.split(" ")
        val esHits = words.count { it in SPANISH_HINTS }
        return if (esHits > 0) "es" else "en"
    }

    /**
     * Checks live partial STT transcripts every 100ms.
     * Returns an executable command IMMEDIATELY when the user speaks an unambiguous command phrase
     * (never triggers on open-ended "pon ...", "play ...", or "busca ..." searches so song names aren't cut off!).
     */
    fun matchInstantCommand(
        partialTranscript: String,
        localeMode: VoiceLocaleMode = VoiceLocaleMode.SPANISH_CO
    ): ParsedVoiceCommand? {
        val norm = normalizeText(partialTranscript)
        if (norm.length < 3) return null
        // Avoid firing prematurely on compound chains
        if (norm.contains(" y ") || norm.contains(" and ") || norm.contains(" luego ") || norm.contains(" then ")) {
            return null
        }
        // Don't cut off open-ended music searches or free navigation prefixes
        if (SEARCH_PREFIXES.any { norm.startsWith(it.trim()) && norm != "play" && norm != "reproduce" && norm != "reproducir" && norm != "pon musica" && norm != "reproduce musica" && norm != "play music" }) {
            // Only allow if it matches a known POI or explicit non-search command below
            if (norm.startsWith("pon ") || norm.startsWith("ponme ") || norm.startsWith("play ") || norm.startsWith("reproduce ")) {
                if (norm !in PLAY_PHRASES && norm != "play music" && norm != "pon musica" && norm != "reproduce musica") {
                    return null
                }
            }
        }
        // Don't prematurely fire single word "volumen"/"volume"/"limite"/"limit" before number is spoken
        if (norm in setOf("volumen", "volume", "volumen al", "volume to", "limite", "speed limit", "abre", "abrir", "open", "ayuda de", "busca", "find", "llevame", "navigate")) {
            return null
        }
        val lang = detectLanguage(partialTranscript, localeMode)
        val parsed = parseSingle(rawSegment = partialTranscript.trim(), norm = norm, lang = lang, allowImplicitSearch = false)
        return when (parsed) {
            is ParsedVoiceCommand.Unknown,
            is ParsedVoiceCommand.SearchAndPlay -> null
            is ParsedVoiceCommand.OpenAppByName -> null // Let user finish speaking the full app name
            is ParsedVoiceCommand.NavigateDestination -> {
                if (parsed.presetKind == NavPresetKind.FREE_QUERY) null else parsed
            }
            else -> parsed
        }
    }

    fun parse(
        rawTranscript: String,
        localeMode: VoiceLocaleMode = VoiceLocaleMode.SPANISH_CO
    ): ParsedVoiceCommand {
        val norm = normalizeText(rawTranscript)
        val lang = detectLanguage(rawTranscript, localeMode)
        if (norm.isBlank()) return ParsedVoiceCommand.Unknown(rawTranscript, lang)

        // Multi-command chaining ("Pon Feid y sube el volumen", "Pause and open Magic Earth")
        val segments = norm.split(Regex("\\s+(?:y|and|luego|then)\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (segments.size in 2..3 && norm != "pico y placa" && !norm.contains("pico y placa")) {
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
        // 0. Help & Category Guides
        when (norm) {
            "ayuda", "comandos", "que puedes hacer", "help", "commands", "what can you do", "mostrar comandos", "lista de comandos" ->
                return ParsedVoiceCommand.ShowHelp("ALL", show = true, language = lang)
            "ayuda de musica", "ayuda musica", "music help", "comandos de musica" ->
                return ParsedVoiceCommand.ShowHelp("MEDIA", show = true, language = lang)
            "ayuda de volumen", "ayuda volumen", "volume help", "comandos de volumen" ->
                return ParsedVoiceCommand.ShowHelp("VOLUME", show = true, language = lang)
            "ayuda de mapas", "ayuda mapas", "maps help", "navigation help", "comandos de mapas" ->
                return ParsedVoiceCommand.ShowHelp("NAV", show = true, language = lang)
            "ayuda de cabina", "ayuda cabina", "cockpit help", "layout help" ->
                return ParsedVoiceCommand.ShowHelp("LAYOUT", show = true, language = lang)
            "ayuda del carro", "ayuda carro", "car help", "comandos del carro" ->
                return ParsedVoiceCommand.ShowHelp("CAR", show = true, language = lang)
            "ayuda de conduccion", "driving help", "safety help" ->
                return ParsedVoiceCommand.ShowHelp("SAFETY", show = true, language = lang)
            "ayuda de informacion", "info help", "status help" ->
                return ParsedVoiceCommand.ShowHelp("INFO", show = true, language = lang)
            "cerrar ayuda", "close help", "ocultar ayuda", "hide help" ->
                return ParsedVoiceCommand.ShowHelp("ALL", show = false, language = lang)
            "repetir ultimo comando", "repeat last command", "repite comando", "otra vez" ->
                return ParsedVoiceCommand.RepeatLastCommand(lang)
            "desactivar asistente", "apagar asistente", "disable assistant", "turn off assistant" ->
                return ParsedVoiceCommand.DisableAssistant(lang)
        }

        // 1. Magic Earth Navigation & Colombian POIs
        when (norm) {
            "llevame a casa", "ir a casa", "a casa", "go home", "drive home", "navigate home", "take me home" ->
                return ParsedVoiceCommand.NavigateDestination("Casa", NavPresetKind.HOME, lang)
            "llevame al trabajo", "ir al trabajo", "al trabajo", "drive to work", "go to work", "navigate to work" ->
                return ParsedVoiceCommand.NavigateDestination("Trabajo", NavPresetKind.WORK, lang)
            "volver al parqueo", "donde parquee", "mi carro", "find my car", "parking pin", "back to car" ->
                return ParsedVoiceCommand.NavigateDestination("Parqueo", NavPresetKind.PARKING_PIN, lang)
            "guardar parqueo", "guarda parqueo", "save parking", "save parking spot", "pin parking" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.SAVE_PARKING_PIN, lang)
            "borrar parqueo", "clear parking", "clear parking pin", "delete parking pin" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLEAR_PARKING_PIN, lang)
            "busca gasolina", "busca gasolinera", "busca una gasolinera", "gasolina", "gasolinera",
            "estacion de servicio", "gas station", "find gas", "find gas station", "find a gas station" ->
                return ParsedVoiceCommand.NavigateDestination("Gasolinera", NavPresetKind.GAS_STATION, lang)
            "busca terpel", "find terpel", "terpel" ->
                return ParsedVoiceCommand.NavigateDestination("Terpel", NavPresetKind.FREE_QUERY, lang)
            "busca parqueadero", "parqueadero", "parking", "find parking" ->
                return ParsedVoiceCommand.NavigateDestination("Parqueadero", NavPresetKind.PARKING_LOT, lang)
            "busca cafe", "quiero cafe", "cafeteria", "find coffee", "coffee shop" ->
                return ParsedVoiceCommand.NavigateDestination("Cafe", NavPresetKind.COFFEE, lang)
            "busca restaurante", "restaurante", "comida", "find restaurant", "restaurant" ->
                return ParsedVoiceCommand.NavigateDestination("Restaurante", NavPresetKind.FREE_QUERY, lang)
            "busca farmacia", "farmacia", "drogueria", "find pharmacy", "pharmacy" ->
                return ParsedVoiceCommand.NavigateDestination("Drogueria farmacia", NavPresetKind.FREE_QUERY, lang)
            "busca hospital", "hospital", "clinica", "urgencias", "find hospital" ->
                return ParsedVoiceCommand.NavigateDestination("Hospital clinica", NavPresetKind.FREE_QUERY, lang)
            "busca banco", "banco", "find bank" ->
                return ParsedVoiceCommand.NavigateDestination("Banco", NavPresetKind.FREE_QUERY, lang)
            "busca cajero", "cajero", "cajero automatico", "find atm", "atm" ->
                return ParsedVoiceCommand.NavigateDestination("Cajero automatico", NavPresetKind.FREE_QUERY, lang)
            "busca supermercado", "supermercado", "mercado", "find supermarket", "grocery" ->
                return ParsedVoiceCommand.NavigateDestination("Supermercado", NavPresetKind.FREE_QUERY, lang)
            "busca taller", "taller", "taller mecanico", "find mechanic", "mechanic" ->
                return ParsedVoiceCommand.NavigateDestination("Taller mecanico", NavPresetKind.FREE_QUERY, lang)
            "busca lavadero", "lavadero", "lavar carro", "find car wash", "car wash" ->
                return ParsedVoiceCommand.NavigateDestination("Lavadero de carros", NavPresetKind.FREE_QUERY, lang)
            "busca montallantas", "montallantas", "llantas", "find tire shop", "tire shop" ->
                return ParsedVoiceCommand.NavigateDestination("Montallantas", NavPresetKind.FREE_QUERY, lang)
            "busca centro comercial", "centro comercial", "find shopping mall", "mall" ->
                return ParsedVoiceCommand.NavigateDestination("Centro comercial", NavPresetKind.FREE_QUERY, lang)
            "busca aeropuerto", "aeropuerto", "find airport", "airport" ->
                return ParsedVoiceCommand.NavigateDestination("Aeropuerto", NavPresetKind.FREE_QUERY, lang)
            "busca cai", "cai", "policia", "find police", "find police station" ->
                return ParsedVoiceCommand.NavigateDestination("CAI policia", NavPresetKind.FREE_QUERY, lang)
            "busca peaje", "peaje", "find toll", "find toll booth" ->
                return ParsedVoiceCommand.NavigateDestination("Peaje", NavPresetKind.FREE_QUERY, lang)
            "busca hotel", "hotel", "find hotel" ->
                return ParsedVoiceCommand.NavigateDestination("Hotel", NavPresetKind.FREE_QUERY, lang)
            "busca gimnasio", "gimnasio", "find gym" ->
                return ParsedVoiceCommand.NavigateDestination("Gimnasio", NavPresetKind.FREE_QUERY, lang)
            "busca panaderia", "panaderia", "find bakery", "bakery" ->
                return ParsedVoiceCommand.NavigateDestination("Panaderia", NavPresetKind.FREE_QUERY, lang)
            "abre magic earth", "magic earth", "abre mapas", "abrir mapas", "open magic earth", "open maps" ->
                return ParsedVoiceCommand.NavigateDestination("", NavPresetKind.OPEN_MAPS, lang)
        }

        // 2. Layouts, Pages, Drawers & Modals
        when (norm) {
            "vista zen", "modo zen vista", "zen layout", "studio zen" ->
                return ParsedVoiceCommand.SetLayoutStyle(CockpitLayoutStyle.STUDIO_ZEN, lang)
            "vista tarjetas", "cards layout", "telemetry deck", "modo tarjetas" ->
                return ParsedVoiceCommand.SetLayoutStyle(CockpitLayoutStyle.CLASSIC_DECK, lang)
            "pagina 1", "pagina uno", "page 1", "page one" ->
                return ParsedVoiceCommand.NavigatePage(0, 0, lang)
            "pagina 2", "pagina dos", "page 2", "page two" ->
                return ParsedVoiceCommand.NavigatePage(1, 0, lang)
            "pagina 3", "pagina tres", "page 3", "page three" ->
                return ParsedVoiceCommand.NavigatePage(2, 0, lang)
            "siguiente pagina", "next page" ->
                return ParsedVoiceCommand.NavigatePage(null, +1, lang)
            "pagina anterior", "previous page", "prev page" ->
                return ParsedVoiceCommand.NavigatePage(null, -1, lang)
            "abrir aplicaciones", "abre aplicaciones", "open app drawer", "open apps", "app drawer" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_DRAWER, lang)
            "cerrar aplicaciones", "close app drawer", "close apps" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLOSE_DRAWER, lang)
            "abrir ajustes", "abre ajustes", "open settings", "configuracion" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_SETTINGS, lang)
            "cerrar ajustes", "close settings" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLOSE_SETTINGS, lang)
            "editar tarjetas", "edit cards", "selector de tarjetas" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_CARD_EDITOR, lang)
            "cerrar selector", "close card editor" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLOSE_CARD_EDITOR, lang)
            "cambiar limite de velocidad", "open speed limit", "configurar limite" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_SPEED_LIMIT_DIALOG, lang)
            "abrir ecualizador", "abre ecualizador", "open equalizer", "open eq", "audio dsp" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_EQUALIZER, lang)
            "cerrar ecualizador", "close equalizer", "close eq" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLOSE_EQUALIZER, lang)
            "limpiar pantalla", "screen clean", "screen clean mode", "modo limpieza" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLEAN_SCREEN_ON, lang)
            "salir de limpieza", "exit screen clean", "cerrar limpieza" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLEAN_SCREEN_OFF, lang)
            "pantalla completa", "fullscreen", "fullscreen mode", "modo inmersivo" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.IMMERSIVE_MODE, true, lang)
            "mostrar barras", "show system bars", "salir pantalla completa" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.IMMERSIVE_MODE, false, lang)
            "interfaz mas grande", "mas grande", "larger ui", "zoom in" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.SCALE_UP, lang)
            "interfaz mas pequena", "mas pequena", "smaller ui", "zoom out" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.SCALE_DOWN, lang)
            "tamano normal", "reset ui scale", "escala normal" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.SCALE_RESET, lang)
            "espejo hud", "mirror hud", "modo espejo" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.HUD_MIRROR, true, lang)
            "hud normal", "normal display", "quitar espejo" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.HUD_MIRROR, false, lang)
            "idioma espanol", "espanol", "switch to spanish", "spanish" ->
                return ParsedVoiceCommand.SetAppLanguage(AppLanguage.SPANISH, "es")
            "idioma ingles", "ingles", "switch to english", "english" ->
                return ParsedVoiceCommand.SetAppLanguage(AppLanguage.ENGLISH, "en")
            "idioma automatico", "auto language" ->
                return ParsedVoiceCommand.SetAppLanguage(AppLanguage.SYSTEM, lang)
            "ver velocimetro", "show speedometer" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.FOCUS_SPEEDOMETER, lang)
            "ver dinamica", "show dynamics" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.FOCUS_DYNAMICS, lang)
            "ver brujula", "show compass" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.FOCUS_COMPASS, lang)
            "ver viaje", "show trip computer", "show trip" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.FOCUS_TRIP, lang)
        }

        // 3. Drive Mood, Theme, Gauges, Glass, Accent, Wallpapers & Car Silhouettes
        when (norm) {
            "modo sport", "sport mode", "modo deportivo", "sport gt" ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.SPORT_GT, lang)
            "modo eco", "eco mode", "modo zen" ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.ECO, lang)
            "modo ciudad", "city mode", "modo city" ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.CITY, lang)
            "modo crucero nocturno", "night cruise mode", "night cruise" ->
                return ParsedVoiceCommand.SwitchDriveMood(DriveMoodMode.NIGHT_CRUISE, lang)
            "modo noche", "night mode", "modo oscuro", "dark mode" ->
                return ParsedVoiceCommand.ToggleNightMode(dark = true, language = lang)
            "modo dia", "day mode", "modo claro", "light mode" ->
                return ParsedVoiceCommand.ToggleNightMode(dark = false, language = lang)
            "tema automatico", "auto theme", "modo automatico" ->
                return ParsedVoiceCommand.SetThemeMode(ThemeMode.AUTO_TUNNEL, lang)
            "activar anti reflejo", "anti glare on", "atenuar pantalla" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.NIGHT_DIMMER, true, lang)
            "desactivar anti reflejo", "anti glare off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.NIGHT_DIMMER, false, lang)
            "brillo automatico", "auto brightness on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.AUTO_BRIGHTNESS, true, lang)
            "brillo manual", "auto brightness off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.AUTO_BRIGHTNESS, false, lang)
            "modo rave", "rave mode", "rave cave", "light show", "modo fiesta" ->
                return ParsedVoiceCommand.ToggleRaveCave(enable = true, language = lang)
            "salir de rave", "exit rave", "cerrar rave", "stop light show" ->
                return ParsedVoiceCommand.ToggleRaveCave(enable = false, language = lang)
            "reloj neon", "neon arc gauge", "neon gauge" ->
                return ParsedVoiceCommand.SetGaugeSkin(GaugeSkin.GT_NEON_ARC, lang)
            "reloj doble", "dual tach gauge", "dual tach" ->
                return ParsedVoiceCommand.SetGaugeSkin(GaugeSkin.DUAL_TACH, lang)
            "reloj hud", "night hud gauge", "hud gauge" ->
                return ParsedVoiceCommand.SetGaugeSkin(GaugeSkin.NIGHT_HUD, lang)
            "cristal aero", "aero glass style", "aero glass" ->
                return ParsedVoiceCommand.SetGlassStyle(GlassStyle.TRANSLUCENT, lang)
            "cristal ahumado", "smoked glass style", "smoked glass" ->
                return ParsedVoiceCommand.SetGlassStyle(GlassStyle.SMOKED_DARK, lang)
            "alto contraste", "high contrast glass", "high contrast" ->
                return ParsedVoiceCommand.SetGlassStyle(GlassStyle.HIGH_CONTRAST, lang)
            "color de caratula", "album art color" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.DYNAMIC_ALBUM_ART, lang)
            "color de fondo", "wallpaper color" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.DYNAMIC_WALLPAPER, lang)
            "color cian", "cyan accent", "hyper cyan" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.HYPER_CYAN, lang)
            "color rojo", "red accent", "crimson accent" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.GT_CRIMSON, lang)
            "color verde", "green accent", "acid green" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.ACID_GREEN, lang)
            "color ambar", "amber accent", "sunset amber" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.SUNSET_AMBER, lang)
            "color violeta", "violet accent", "purple accent" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.VIOLET_PULSE, lang)
            "color titanio", "silver accent", "ice silver" ->
                return ParsedVoiceCommand.SetAccentPreset(AccentPreset.ICE_SILVER, lang)
            "fondo spark gt", "spark gt wallpaper" ->
                return ParsedVoiceCommand.SetWallpaper(WallpaperTheme.SPARK_GT, lang)
            "fondo neon", "neon wallpaper" ->
                return ParsedVoiceCommand.SetWallpaper(WallpaperTheme.CYBERPUNK, lang)
            "fondo montana", "mountain wallpaper" ->
                return ParsedVoiceCommand.SetWallpaper(WallpaperTheme.MOUNTAIN, lang)
            "ocultar iconos spark", "hide spark icons", "sin iconos spark" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.HIDE_SPARK_ICONS, true, lang)
            "mostrar iconos spark", "show spark icons" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.HIDE_SPARK_ICONS, false, lang)
            "silueta cupe", "coupe silhouette", "sport coupe" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.SPORT_COUPE, language = lang)
            "silueta hatchback", "hatchback silhouette", "hatchback" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.HATCHBACK, language = lang)
            "silueta sedan", "sedan silhouette" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.SEDAN, language = lang)
            "silueta suv", "suv silhouette" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.SUV, language = lang)
            "silueta pickup", "pickup silhouette" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.PICKUP, language = lang)
            "silueta electrica", "electric gt silhouette", "ev silhouette" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.ELECTRIC_GT, language = lang)
            "silueta minima", "minimal horizon" ->
                return ParsedVoiceCommand.SelectSilhouette(VehicleSilhouette.NONE_HORIZON, language = lang)
            "cambiar silueta", "next car silhouette", "siguiente silueta" ->
                return ParsedVoiceCommand.SelectSilhouette(null, cycleNext = true, language = lang)
        }

        // 4. Driving, Speed Limits, Calibration & Safety
        val limitRegex = Regex("^(?:limite|speed limit|set speed limit)(?: de| a| to)? (\\d{2,3})$")
        limitRegex.find(norm)?.let { m ->
            val v = m.groupValues[1].toIntOrNull()?.coerceIn(20, 220)
            if (v != null) return ParsedVoiceCommand.SetSpeedLimit(v, lang)
        }
        when (norm) {
            "desactivar limite", "speed limit off", "apagar limite", "sin limite" ->
                return ParsedVoiceCommand.SetSpeedLimit(0, lang)
            "sonido de limite", "speed chime on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.SPEED_LIMIT_SOUND, true, lang)
            "sin sonido de limite", "speed chime off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.SPEED_LIMIT_SOUND, false, lang)
            "calibrar sensores", "calibrate sensors", "calibrar imu" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CALIBRATE_IMU, lang)
            "dinamica automatica", "dynamics auto" ->
                return ParsedVoiceCommand.SetDynamicsDirection(MotionDirection.AUTO, lang)
            "simular avance", "dynamics forward" ->
                return ParsedVoiceCommand.SetDynamicsDirection(MotionDirection.FORWARD, lang)
            "simular reversa", "dynamics reverse" ->
                return ParsedVoiceCommand.SetDynamicsDirection(MotionDirection.REVERSE, lang)
            "reiniciar viaje", "reset trip" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.RESET_TRIP, lang)
            "borrar alertas de parqueo", "clear park alerts" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CLEAR_PARK_ALERTS, lang)
            "activar tunel automatico", "tunnel mode on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.TUNNEL_AUTO_DARK, true, lang)
            "desactivar tunel automatico", "tunnel mode off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.TUNNEL_AUTO_DARK, false, lang)
            "suavizado gps activo", "gps smoothing on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.GPS_SMOOTHING, true, lang)
            "suavizado gps apagado", "gps smoothing off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.GPS_SMOOTHING, false, lang)
            "activar bloqueo conductor", "driver lock on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.DRIVER_LOCK, true, lang)
            "desactivar bloqueo conductor", "driver lock off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.DRIVER_LOCK, false, lang)
            "modo pasajero", "passenger override" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.SYNC_PASSENGER_OVERRIDE, lang)
        }

        // 5. Status & Telemetry Readouts
        when (norm) {
            "que velocidad llevo", "velocidad actual", "what is my speed", "current speed", "my speed" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.SPEED, lang)
            "velocidad maxima", "max speed" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.MAX_SPEED, lang)
            "velocidad promedio", "average speed" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.AVG_SPEED, lang)
            "cuanto he recorrido", "distancia de viaje", "trip distance" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.TRIP_DISTANCE, lang)
            "que hora es", "hora", "what time is it", "current time", "time" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.TIME, lang)
            "que fecha es hoy", "fecha", "what is the date", "date" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.DATE, lang)
            "hacia donde voy", "rumbo", "what is my heading", "heading" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.HEADING, lang)
            "que altitud hay", "altitud", "what is altitude", "altitude" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.ALTITUDE, lang)
            "cuantos satelites", "satelites", "how many satellites", "gps status" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.SATELLITES, lang)
            "tengo pico y placa", "pico y placa", "pico y placa status" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.PICO_PLACA, lang)
            "puntaje de manejo", "eco score", "smoothness score" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.ECO_SCORE, lang)
            "a que hora anochece", "atardecer", "sunset time", "sunrise time" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.SUNSET, lang)
            "cuanta memoria queda", "memoria ram", "ram status", "free memory" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.RAM, lang)
            "optimizar memoria", "limpiar memoria", "clean memory", "trim ram" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.TRIM_RAM, lang)
            "que volumen tengo", "current volume" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.VOLUME, lang)
            "cual es el limite", "current speed limit" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.SPEED_LIMIT, lang)
            "cual es la inclinacion", "inclinacion", "road grade", "slope" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.SLOPE, lang)
            "alertas de parqueo", "park watch status" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.PARK_WATCH, lang)
            "buscar actualizaciones", "check updates", "ota check" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.CHECK_OTA, lang)
            "que version es", "app version", "version" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.VERSION, lang)
            "que cancion suena", "what song is playing", "current song" ->
                return ParsedVoiceCommand.QueryStatus(StatusQueryType.CURRENT_SONG, lang)
            "sincronizar musica", "sync music" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.REFRESH_DASHBEAT, lang)
            "abrir dashbeat", "abre dashbeat", "open dashbeat" ->
                return ParsedVoiceCommand.CockpitAction(CockpitUiActionType.OPEN_DASHBEAT, lang)
            "activar respuestas de voz", "voice replies on", "tts on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.TTS_CONFIRMATION, true, lang)
            "silenciar respuestas", "voice replies off", "tts off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.TTS_CONFIRMATION, false, lang)
            "activar escucha continua", "wake word on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.WAKE_WORD, true, lang)
            "pausar escucha continua", "wake word off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.WAKE_WORD, false, lang)
        }

        // 6. Media Controls, Seek, EQ & Bass Boost
        when (norm) {
            "reiniciar cancion", "restart song", "desde el inicio" ->
                return ParsedVoiceCommand.RestartTrack(lang)
            "adelantar 10 segundos", "adelanta 10", "forward 10 seconds", "skip 10" ->
                return ParsedVoiceCommand.SeekRelative(+10_000L, lang)
            "adelantar 30 segundos", "adelanta 30", "forward 30 seconds", "skip 30" ->
                return ParsedVoiceCommand.SeekRelative(+30_000L, lang)
            "retroceder 10 segundos", "retrocede 10", "rewind 10 seconds", "back 10" ->
                return ParsedVoiceCommand.SeekRelative(-10_000L, lang)
            "retroceder 30 segundos", "retrocede 30", "rewind 30 seconds", "back 30" ->
                return ParsedVoiceCommand.SeekRelative(-30_000L, lang)
            "ecualizador plano", "eq flat" ->
                return ParsedVoiceCommand.SetEqPreset(EqPreset.FLAT, lang)
            "ecualizador bajos", "eq deep bass" ->
                return ParsedVoiceCommand.SetEqPreset(EqPreset.DEEP_BASS, lang)
            "ecualizador club", "eq spark club" ->
                return ParsedVoiceCommand.SetEqPreset(EqPreset.SPARK_CLUB, lang)
            "ecualizador voz", "eq highway vocal" ->
                return ParsedVoiceCommand.SetEqPreset(EqPreset.VOCAL_CLEAR, lang)
            "bajos al maximo", "max bass boost" ->
                return ParsedVoiceCommand.SetBassBoost(1000, lang)
            "bajos medio", "medium bass boost" ->
                return ParsedVoiceCommand.SetBassBoost(500, lang)
            "sin bajos extra", "bass boost off" ->
                return ParsedVoiceCommand.SetBassBoost(0, lang)
            "activar volumen por velocidad", "speed volume on" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.SPEED_ADAPTIVE_VOLUME, true, lang)
            "desactivar volumen por velocidad", "speed volume off" ->
                return ParsedVoiceCommand.ToggleSetting(ToggleSettingKey.SPEED_ADAPTIVE_VOLUME, false, lang)
            "volumen al maximo", "max volume", "full volume" ->
                return ParsedVoiceCommand.SetVolumePercent(100, lang)
        }

        // Fixed media phrases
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

        // Explicit percentage volume ("volumen al 65", "volume 40")
        val volPercentMatch = Regex("^(?:set )?(?:volume|volumen)(?: to| al| a)? (\\d{1,3})(?: percent| por ciento)?$").find(norm)
        if (volPercentMatch != null) {
            val pct = volPercentMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
            if (pct != null) return ParsedVoiceCommand.SetVolumePercent(pct, lang)
        }

        // 7. System Shortcuts & Open App by Name
        when (norm) {
            "ajustes bluetooth", "open bluetooth", "bluetooth" ->
                return ParsedVoiceCommand.OpenSystemShortcut(SystemShortcutKind.BLUETOOTH_SETTINGS, lang)
            "ajustes wi fi", "ajustes wifi", "open wi fi", "open wifi", "wifi" ->
                return ParsedVoiceCommand.OpenSystemShortcut(SystemShortcutKind.WIFI_SETTINGS, lang)
            "ajustes android", "open android settings" ->
                return ParsedVoiceCommand.OpenSystemShortcut(SystemShortcutKind.ANDROID_SETTINGS, lang)
            "abre telefono", "abrir telefono", "open phone", "dialer" ->
                return ParsedVoiceCommand.OpenSystemShortcut(SystemShortcutKind.PHONE_DIALER, lang)
        }
        for (prefix in OPEN_APP_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val target = norm.removePrefix(prefix).trim()
                if (target.isNotBlank() && target !in setOf("mapas", "maps", "magic earth", "dashbeat", "ajustes", "settings", "aplicaciones", "apps", "ecualizador", "eq")) {
                    return ParsedVoiceCommand.OpenAppByName(target, lang)
                }
            }
        }

        // 8. Free Navigation Prefix ("llévame a Medellín")
        for (prefix in NAV_PREFIXES) {
            if (norm.startsWith(prefix)) {
                val dest = norm.removePrefix(prefix).trim()
                if (dest.isNotBlank()) {
                    val preset = when (dest) {
                        "casa", "home" -> NavPresetKind.HOME
                        "trabajo", "oficina", "work", "office" -> NavPresetKind.WORK
                        "gasolina", "gas", "gas station", "gasolinera" -> NavPresetKind.GAS_STATION
                        "parqueadero", "parking" -> NavPresetKind.PARKING_LOT
                        else -> NavPresetKind.FREE_QUERY
                    }
                    return ParsedVoiceCommand.NavigateDestination(dest, preset, lang)
                }
            }
        }

        // 9. Partial containment guards for noisy car cabin STT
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

        // 10. Search & Play extraction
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

        if (remainder.isBlank()) return ParsedVoiceCommand.Unknown(rawSegment, lang)

        return ParsedVoiceCommand.SearchAndPlay(
            rawQuery = rawSegment,
            normalizedQuery = remainder,
            searchType = searchType,
            language = lang
        )
    }

    fun similarityScore(aRaw: String, bRaw: String): Float {
        val a = normalizeText(aRaw)
        val b = normalizeText(bRaw)
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        if (b.contains(a) || a.contains(b)) {
            val minLen = min(a.length, b.length).toFloat()
            val maxLen = max(a.length, b.length).toFloat()
            return (0.78f + 0.22f * (minLen / maxLen)).coerceIn(0f, 1f)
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
            (1f - (levenshtein(phonA, phonB).toFloat() / phonMax.toFloat())) * 0.94f
        } else 0f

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
            val bestArtist = library.groupBy { it.artist }.filterKeys { it.isNotBlank() }.entries
                .map { (artist, tracks) -> artist to similarityScore(q, artist) to tracks }
                .maxByOrNull { it.first.second }
            if (bestArtist != null && bestArtist.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(VoiceSearchType.ARTIST, bestArtist.first.first, bestArtist.second, bestArtist.first.second)
            }
        }
        if (preferredType == VoiceSearchType.ANY || preferredType == VoiceSearchType.FOLDER) {
            val bestFolder = library.groupBy { it.folderName }.filterKeys { it.isNotBlank() }.entries
                .map { (folder, tracks) -> folder to similarityScore(q, folder) to tracks }
                .maxByOrNull { it.first.second }
            if (bestFolder != null && bestFolder.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(VoiceSearchType.FOLDER, bestFolder.first.first, bestFolder.second, bestFolder.first.second)
            }
        }
        if (preferredType == VoiceSearchType.ANY || preferredType == VoiceSearchType.ALBUM) {
            val bestAlbum = library.groupBy { it.album }.filterKeys { it.isNotBlank() }.entries
                .map { (album, tracks) -> album to similarityScore(q, album) to tracks }
                .maxByOrNull { it.first.second }
            if (bestAlbum != null && bestAlbum.first.second >= FUZZY_MATCH_THRESHOLD) {
                return FuzzyMatchResult(VoiceSearchType.ALBUM, bestAlbum.first.first, bestAlbum.second, bestAlbum.first.second)
            }
        }
        val bestTrack = library.map { track -> track to similarityScore(q, track.title) }.maxByOrNull { it.second }
        if (bestTrack != null && bestTrack.second >= FUZZY_MATCH_THRESHOLD) {
            return FuzzyMatchResult(VoiceSearchType.TITLE, bestTrack.first.title, listOf(bestTrack.first), bestTrack.second)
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
