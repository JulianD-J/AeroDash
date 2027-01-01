package com.example.util

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.model.AppLanguage
import java.util.Locale

val LocalAeroIsSpanish = compositionLocalOf { false }
val LocalAeroLocale = compositionLocalOf<Locale> { Locale.getDefault() }
val LocalAeroResources = compositionLocalOf<Resources?> { null }

/**
 * Resolves the active UI locale for real-time switching between System, Spanish (CO), and English (US)
 * without restarting MainActivity or interrupting GPS / DashBeat playback.
 */
fun resolveAppLocale(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): Locale {
    return when (language) {
        AppLanguage.SPANISH -> Locale.forLanguageTag("es-CO")
        AppLanguage.ENGLISH -> Locale.US
        AppLanguage.SYSTEM -> systemLocale
    }
}

fun isSpanishLocale(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): Boolean {
    return resolveAppLocale(language, systemLocale).language.startsWith("es", ignoreCase = true)
}

/**
 * Provides localized Resources + locale flags WITHOUT overriding LocalContext,
 * so Activity-scoped APIs (permission launchers, photo picker, ROLE_HOME) keep working safely.
 */
@Composable
fun ProvideAeroLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val systemLocale = remember(baseConfig) {
        baseConfig.locales.get(0) ?: Locale.getDefault()
    }
    val targetLocale = remember(language, systemLocale) {
        resolveAppLocale(language, systemLocale)
    }
    val localizedResources: Resources = remember(baseContext, baseConfig, targetLocale, language) {
        if (language == AppLanguage.SYSTEM) {
            baseContext.resources
        } else {
            val config = Configuration(baseConfig).apply {
                setLocale(targetLocale)
            }
            baseContext.createConfigurationContext(config).resources
        }
    }
    val isSpanish = remember(targetLocale) {
        targetLocale.language.startsWith("es", ignoreCase = true)
    }

    CompositionLocalProvider(
        LocalAeroIsSpanish provides isSpanish,
        LocalAeroLocale provides targetLocale,
        LocalAeroResources provides localizedResources,
        content = content
    )
}

@Composable
fun aeroString(@StringRes resId: Int): String {
    val res = LocalAeroResources.current ?: LocalContext.current.resources
    return res.getString(resId)
}

@Composable
fun aeroString(@StringRes resId: Int, vararg formatArgs: Any): String {
    val res = LocalAeroResources.current ?: LocalContext.current.resources
    return res.getString(resId, *formatArgs)
}

/**
 * Fast bilingual helper for dynamic labels and enum display titles that follow the active in-app language.
 */
@Composable
fun tr(en: String, es: String): String {
    return if (LocalAeroIsSpanish.current) es else en
}
