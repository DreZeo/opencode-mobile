package ai.opencode.core.ui

import ai.opencode.core.sharing.SharedKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Settings → Appearance's global UI font choice. */
@Serializable
enum class AppUIFont {
    @SerialName("inter") Inter,
    @SerialName("system") System,
    @SerialName("openmono") OpenMono,
    @SerialName("commit-mono") CommitMono,
}

/** Settings → Appearance's code and tool-output font choice. */
@Serializable
enum class AppCodeFont {
    @SerialName("openmono") OpenMono,
    @SerialName("system") System,
    @SerialName("commit-mono") CommitMono,
}

/** Settings → Appearance's Reduce Motion override. */
@Serializable
enum class ReduceMotionPreference {
    @SerialName("system") System,
    @SerialName("on") On,
    @SerialName("off") Off,
}

/** Global UI text size as a whole-number percentage. */
object AppearanceTextSize {
    const val minimum = 80
    const val maximum = 140
    const val default = 100

    fun clamp(percent: Int): Int = percent.coerceIn(minimum, maximum)

    /** The app's effective font scale: Android's system scale multiplied by this percentage. */
    fun effectiveScale(systemFontScale: Float, percent: Int): Float = systemFontScale * clamp(percent) / 100f
}

/**
 * Settings → Appearance's persisted choices, same names and defaults. Mutate only from the Settings
 * reducer.
 */
object ThemeSharedKeys {
    /** The chosen theme; [AppTheme.OpenCode] (the desktop brand palette) by default on this branch. */
    val appTheme = SharedKey.appStorage("appearance-theme", AppTheme.OpenCode)

    /** System / Light / Dark override; [AppearanceColorScheme.System] by default. */
    val appearanceColorScheme = SharedKey.appStorage("appearance-color-scheme", AppearanceColorScheme.System)

    /** Whole-number UI text-size percentage, multiplied with Android's system font scale. */
    val appearanceTextSize = SharedKey.appStorage("appearance-text-size", AppearanceTextSize.default)

    /** App-wide UI font. */
    val appearanceUIFont = SharedKey.appStorage("appearance-ui-font", AppUIFont.Inter)

    /** Code, inline-code and tool-output font. */
    val appearanceCodeFont = SharedKey.appStorage("appearance-code-font", AppCodeFont.OpenMono)

    /** Reduce Motion override; follows Android by default. */
    val appearanceReduceMotion = SharedKey.appStorage("appearance-reduce-motion", ReduceMotionPreference.System)
}
