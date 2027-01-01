package com.example

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppLanguage
import com.example.model.DashboardState
import com.example.util.PreferencesManager
import com.example.util.isSpanishLocale
import com.example.util.resolveAppLocale
import com.example.viewmodel.DashboardViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class AeroDashV2FeaturesRobolectricTest {

    @Test
    fun `AppLanguage resolves System Spanish and English locales accurately`() {
        assertEquals("es", resolveAppLocale(AppLanguage.SPANISH, Locale.US).language)
        assertEquals("en", resolveAppLocale(AppLanguage.ENGLISH, Locale.forLanguageTag("es-CO")).language)
        assertEquals("es", resolveAppLocale(AppLanguage.SYSTEM, Locale.forLanguageTag("es-ES")).language)
        assertEquals("en", resolveAppLocale(AppLanguage.SYSTEM, Locale.US).language)

        assertTrue(isSpanishLocale(AppLanguage.SPANISH, Locale.US))
        assertFalse(isSpanishLocale(AppLanguage.ENGLISH, Locale.forLanguageTag("es-CO")))
        assertTrue(isSpanishLocale(AppLanguage.SYSTEM, Locale.forLanguageTag("es-CO")))
        assertFalse(isSpanishLocale(AppLanguage.SYSTEM, Locale.US))
    }

    @Test
    fun `DashboardState defaults keep Spark GT icons and assistant enabled on System language`() {
        val defaults = DashboardState()
        assertEquals(AppLanguage.SYSTEM, defaults.appLanguage)
        assertFalse(defaults.hideSparkGtIcons)
        assertTrue(defaults.assistantEnabled)
    }

    @Test
    fun `PreferencesManager persists language hide icons and assistant toggle`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = PreferencesManager(app)

        prefs.saveAppLanguage(AppLanguage.SPANISH)
        prefs.saveHideSparkGtIcons(true)
        prefs.saveAssistantEnabled(false)

        val saved = prefs.preferencesFlow.first()
        assertEquals(AppLanguage.SPANISH, saved.appLanguage)
        assertTrue(saved.hideSparkGtIcons)
        assertFalse(saved.assistantEnabled)

        // Restore defaults cleanly
        prefs.saveAppLanguage(AppLanguage.SYSTEM)
        prefs.saveHideSparkGtIcons(false)
        prefs.saveAssistantEnabled(true)
    }

    @Test
    fun `Spanish string resources resolve properly for es-CO locale`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val esConfig = Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("es-CO"))
        }
        val esRes = app.createConfigurationContext(esConfig).resources

        assertEquals("Ocultar íconos Spark GT", esRes.getString(R.string.toggle_hide_spark_title))
        assertEquals("Activar asistente de voz", esRes.getString(R.string.toggle_assistant_title))
        assertEquals("ASISTENTE DESACTIVADO", esRes.getString(R.string.assistant_disabled_label))
        assertEquals("Español", esRes.getString(R.string.lang_spanish))
        assertEquals("AERODASH LISTO", esRes.getString(R.string.label_ready_greeting_clean))
        assertEquals("SALIR DE RAVE CAVE", esRes.getString(R.string.rave_exit))
    }

    @Test
    fun `DashboardViewModel toggles hide Spark GT icons assistant and language`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        vm.setAppLanguage(AppLanguage.SPANISH)
        assertEquals(AppLanguage.SPANISH, vm.uiState.value.appLanguage)

        vm.setHideSparkGtIcons(true)
        assertTrue(vm.uiState.value.hideSparkGtIcons)
        vm.toggleHideSparkGtIcons()
        assertFalse(vm.uiState.value.hideSparkGtIcons)

        vm.setAssistantEnabled(false)
        assertFalse(vm.uiState.value.assistantEnabled)
        assertFalse(vm.voiceUiState.value.isOverlayVisible)
        vm.toggleAssistantEnabled()
        assertTrue(vm.uiState.value.assistantEnabled)
    }
}
