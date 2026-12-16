package ai.opencode.feature.settings

import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.sharing.TranscriptVerbosity
import ai.opencode.core.sharing.TranscriptWidth
import ai.opencode.core.store.TestStore
import ai.opencode.core.testing.TestIsolationRule
import ai.opencode.core.ui.AppCodeFont
import ai.opencode.core.ui.AppTheme
import ai.opencode.core.ui.AppUIFont
import ai.opencode.core.ui.AppearanceColorScheme
import ai.opencode.core.ui.ReduceMotionPreference
import ai.opencode.core.ui.ThemeSharedKeys
import ai.opencode.server.OpenCodeServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Home's `.settings(…)` actions are [HomeSettingsFeature]'s here, so that reducer is driven. */
class ThemePaletteTests {
    @get:Rule val isolation = TestIsolationRule()

    @Test fun appearanceSettingsActionsPersistViaSharedAndPlaySelectionHaptic() = runTest {
        val recordedHaptics = HapticsRecorder()
        val shared = SettingsTestShared()
        val server = OpenCodeServer(url = "http://localhost:9", username = "", password = "")
        val store = TestStore(HomeSettingsFeature.State(server = server), HomeSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[HapticsClient] = recordedHaptics.client
        }
        shared.set(ThemeSharedKeys.appTheme, AppTheme.System)
        shared.set(ThemeSharedKeys.appearanceColorScheme, AppearanceColorScheme.System)
        shared.set(SharedKeys.returnKeySends, true)

        store.send(HomeSettingsFeature.Action.AppThemeChanged(AppTheme.TokyoNight))
        assertEquals(AppTheme.TokyoNight, shared.get(ThemeSharedKeys.appTheme))
        assertEquals(listOf("selection"), recordedHaptics.value)

        // Sending the same theme is a quiet no-op.
        store.send(HomeSettingsFeature.Action.AppThemeChanged(AppTheme.TokyoNight))
        assertEquals(listOf("selection"), recordedHaptics.value)

        store.send(HomeSettingsFeature.Action.AppearanceColorSchemeChanged(AppearanceColorScheme.Dark))
        assertEquals(AppearanceColorScheme.Dark, shared.get(ThemeSharedKeys.appearanceColorScheme))
        assertEquals(listOf("selection", "selection"), recordedHaptics.value)

        // Sending the same mode is a quiet no-op.
        store.send(HomeSettingsFeature.Action.AppearanceColorSchemeChanged(AppearanceColorScheme.Dark))
        assertEquals(listOf("selection", "selection"), recordedHaptics.value)

        store.send(HomeSettingsFeature.Action.ReturnKeySendsChanged(false))
        assertFalse(shared.get(SharedKeys.returnKeySends))
        store.send(HomeSettingsFeature.Action.ReturnKeySendsChanged(false))
        assertFalse(shared.get(SharedKeys.returnKeySends))
        store.send(HomeSettingsFeature.Action.ReturnKeySendsChanged(true))
        assertTrue(shared.get(SharedKeys.returnKeySends))

        assertFalse(shared.get(SharedKeys.showThinking))
        store.send(HomeSettingsFeature.Action.ShowThinkingChanged(true))
        assertTrue(shared.get(SharedKeys.showThinking))

        assertEquals(TranscriptVerbosity.Low, shared.get(SharedKeys.transcriptVerbosity))
        store.send(HomeSettingsFeature.Action.TranscriptVerbosityChanged(TranscriptVerbosity.High))
        assertEquals(TranscriptVerbosity.High, shared.get(SharedKeys.transcriptVerbosity))
        store.finish()
    }

    @Test fun appearanceAndTranscriptPreferencesPersistClampAndResetIsolation() = runTest {
        val recordedHaptics = HapticsRecorder()
        val shared = SettingsTestShared()
        val store = TestStore(HomeSettingsFeature.State(), HomeSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[HapticsClient] = recordedHaptics.client
        }

        assertEquals(100, shared.get(ThemeSharedKeys.appearanceTextSize))
        assertEquals(AppUIFont.Inter, shared.get(ThemeSharedKeys.appearanceUIFont))
        assertEquals(AppCodeFont.OpenMono, shared.get(ThemeSharedKeys.appearanceCodeFont))
        assertEquals(ReduceMotionPreference.System, shared.get(ThemeSharedKeys.appearanceReduceMotion))
        assertFalse(shared.get(SharedKeys.wrapCodeBlocks))
        assertEquals(TranscriptWidth.Comfortable, shared.get(SharedKeys.transcriptWidth))
        assertFalse(shared.get(SharedKeys.showTurnDiffs))

        store.send(HomeSettingsFeature.Action.AppearanceTextSizeChanged(115))
        assertEquals(115, shared.get(ThemeSharedKeys.appearanceTextSize))
        store.send(HomeSettingsFeature.Action.AppearanceTextSizeChanged(200))
        assertEquals(140, shared.get(ThemeSharedKeys.appearanceTextSize))
        store.send(HomeSettingsFeature.Action.AppearanceTextSizeChanged(50))
        assertEquals(80, shared.get(ThemeSharedKeys.appearanceTextSize))

        store.send(HomeSettingsFeature.Action.AppearanceUIFontChanged(AppUIFont.CommitMono))
        store.send(HomeSettingsFeature.Action.AppearanceCodeFontChanged(AppCodeFont.System))
        store.send(HomeSettingsFeature.Action.AppearanceReduceMotionChanged(ReduceMotionPreference.On))
        assertEquals(AppUIFont.CommitMono, shared.get(ThemeSharedKeys.appearanceUIFont))
        assertEquals(AppCodeFont.System, shared.get(ThemeSharedKeys.appearanceCodeFont))
        assertEquals(ReduceMotionPreference.On, shared.get(ThemeSharedKeys.appearanceReduceMotion))
        assertEquals(listOf("selection", "selection", "selection"), recordedHaptics.value)

        store.send(HomeSettingsFeature.Action.WrapCodeBlocksChanged(true))
        store.send(HomeSettingsFeature.Action.TranscriptWidthChanged(TranscriptWidth.Wide))
        store.send(HomeSettingsFeature.Action.ShowTurnDiffsChanged(true))
        assertTrue(shared.get(SharedKeys.wrapCodeBlocks))
        assertEquals(TranscriptWidth.Wide, shared.get(SharedKeys.transcriptWidth))
        assertTrue(shared.get(SharedKeys.showTurnDiffs))
        assertEquals(listOf("selection", "selection", "selection", "selection"), recordedHaptics.value)

        shared.set(SharedKeys.returnKeySends, false)
        shared.set(SharedKeys.showThinking, true)
        store.send(HomeSettingsFeature.Action.AppThemeChanged(AppTheme.TokyoNight))
        store.send(HomeSettingsFeature.Action.AppearanceColorSchemeChanged(AppearanceColorScheme.Dark))
        store.send(HomeSettingsFeature.Action.AppearanceTextSizeChanged(130))
        store.send(HomeSettingsFeature.Action.AppearanceUIFontChanged(AppUIFont.OpenMono))
        store.send(HomeSettingsFeature.Action.AppearanceCodeFontChanged(AppCodeFont.CommitMono))
        store.send(HomeSettingsFeature.Action.AppearanceReduceMotionChanged(ReduceMotionPreference.Off))

        store.send(HomeSettingsFeature.Action.ResetAppearanceDefaults)
        assertEquals(AppTheme.OpenCode, shared.get(ThemeSharedKeys.appTheme))
        assertEquals(AppearanceColorScheme.System, shared.get(ThemeSharedKeys.appearanceColorScheme))
        assertEquals(100, shared.get(ThemeSharedKeys.appearanceTextSize))
        assertEquals(AppUIFont.Inter, shared.get(ThemeSharedKeys.appearanceUIFont))
        assertEquals(AppCodeFont.OpenMono, shared.get(ThemeSharedKeys.appearanceCodeFont))
        assertEquals(ReduceMotionPreference.System, shared.get(ThemeSharedKeys.appearanceReduceMotion))
        assertFalse(shared.get(SharedKeys.returnKeySends))
        assertTrue(shared.get(SharedKeys.showThinking))
        assertTrue(shared.get(SharedKeys.wrapCodeBlocks))
        assertEquals(TranscriptWidth.Wide, shared.get(SharedKeys.transcriptWidth))
        assertTrue(shared.get(SharedKeys.showTurnDiffs))
        store.finish()
    }

    @Test fun textSizeFieldSliderAndStepperStayMappedAndClamp() {
        assertEquals(112, textSizeFromSlider(112.4f))
        assertEquals(80, textSizeFromSlider(20f))
        assertEquals(140, textSizeFromSlider(200f))
        assertEquals(112, typedTextSize("112"))
        assertEquals(null, typedTextSize("79"))
        assertEquals(null, typedTextSize("141"))
        assertEquals(null, typedTextSize("12a"))
        assertEquals(140, commitTextSizeInput("200", previous = 100))
        assertEquals(80, commitTextSizeInput("50", previous = 100))
        assertEquals(112, commitTextSizeInput("not a number", previous = 112))
        assertEquals(112, commitTextSizeInput("", previous = 112))
        assertEquals(105, stepTextSize(100, 5))
        assertEquals(140, stepTextSize(139, 5))
        assertEquals(80, stepTextSize(82, -5))
        assertEquals(80, stepTextSize(80, -5))
    }

    @Test fun themesMatchingFindsAThemeByNameOrId() {
        assertEquals(AppTheme.entries, themesMatching(" "))
        assertEquals(listOf(AppTheme.Gruvbox), themesMatching("GRUV"))
        assertEquals(listOf(AppTheme.RosePine), themesMatching("rose"))
        assertEquals(listOf(AppTheme.TokyoNight), themesMatching("tokyonight"))
        assertEquals(emptyList<AppTheme>(), themesMatching("no such theme"))
    }
}
