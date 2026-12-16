package ai.opencode.core.ui

import ai.opencode.core.R
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Inter (variable) for UI text, OpenMono for code, and Commit Mono for the selectable code/UI
 * option, as the desktop. All OFL-1.1; the APK carries the licence texts (`assets/licenses/`).
 */
object OpenCodeFonts {
    /**
     * Inter at the desktop's weights: Normal → 440 (`--font-weight-regular`), Medium → 530
     * (`--font-weight-medium`), SemiBold → 600, Bold → 670 (`--font-weight-bold`).
     */
    @OptIn(ExperimentalTextApi::class)
    val inter: FontFamily = FontFamily(
        listOf(
            FontWeight.Light to 340,
            FontWeight.Normal to 440,
            FontWeight.Medium to 530,
            FontWeight.SemiBold to 600,
            FontWeight.Bold to 670,
            FontWeight.ExtraBold to 760,
        ).map { (weight, axis) ->
            Font(
                R.font.inter,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(axis)),
            )
        },
    )

    /**
     * OpenMono for code, tool output and paths (desktop `--font-family-mono`). It has two weights:
     * Regular also serves Medium and Bold also serves SemiBold, so no weight is synthesized.
     * Italic is the system's slant of these upright faces.
     */
    val openMono: FontFamily = FontFamily(
        Font(R.font.openmono_regular, FontWeight.Normal),
        Font(R.font.openmono_regular, FontWeight.Medium),
        Font(R.font.openmono_bold, FontWeight.SemiBold),
        Font(R.font.openmono_bold, FontWeight.Bold),
    )

    /** Commit Mono's Regular and Bold cuts; the desktop's bundled option. */
    val commitMono: FontFamily = FontFamily(
        Font(R.font.commitmono_regular, FontWeight.Normal),
        Font(R.font.commitmono_regular, FontWeight.Medium),
        Font(R.font.commitmono_bold, FontWeight.SemiBold),
        Font(R.font.commitmono_bold, FontWeight.Bold),
    )

    val defaultUIFont: FontFamily get() = inter
    val defaultCodeFont: FontFamily get() = openMono

    fun uiFamily(font: AppUIFont): FontFamily = when (font) {
        AppUIFont.Inter -> inter
        AppUIFont.System -> FontFamily.SansSerif
        AppUIFont.OpenMono -> openMono
        AppUIFont.CommitMono -> commitMono
    }

    fun codeFamily(font: AppCodeFont): FontFamily = when (font) {
        AppCodeFont.OpenMono -> openMono
        AppCodeFont.System -> FontFamily.Monospace
        AppCodeFont.CommitMono -> commitMono
    }

    /** The selected UI font inside the app theme; Inter outside it. */
    val system: FontFamily
        @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.uiFont

    /** The selected code font inside the app theme; OpenMono outside it. */
    val monospace: FontFamily
        @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.codeFont
}

/** The theme's UI and code font families with every text style derived from them. */
@Immutable
data class OpenCodeTextScale(
    val uiFont: FontFamily,
    val codeFont: FontFamily,
) {
    private fun style(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) = TextStyle(
        fontFamily = uiFont,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = if (tracking == 0.0) TextUnit.Unspecified else tracking.sp,
    )

    // The desktop scale (13/14/16/20 px at weights 440/530/670) stretched for a phone held
    // closer than a monitor: body text one step up (15 sp), titles medium-weight and tightly
    // tracked like the desktop's `text-16/20-medium`. Everything stays in sp, so font scaling works.

    /** `.largeTitle`: 28/34 medium. */
    val largeTitle = style(28, 34, FontWeight.Medium, -0.4)
    /** `.title` (title1): 24/30 medium. */
    val title1 = style(24, 30, FontWeight.Medium, -0.32)
    /** `.title2`: 20/26 medium (desktop `text-20-medium`). */
    val title2 = style(20, 26, FontWeight.Medium, -0.32)
    /** `.title3`: 18/24 medium. */
    val title3 = style(18, 24, FontWeight.Medium, -0.16)
    /** `.headline`: 16/22 medium (desktop `text-16-medium`). */
    val headline = style(16, 22, FontWeight.Medium, -0.16)
    /** `.body`: 15/23 (desktop markdown 14 px / 160 %). */
    val body = style(15, 23)
    /** `.callout`: 15/21. */
    val callout = style(15, 21)
    /** `.subheadline`: 14/20 (desktop `text-14`). */
    val subheadline = style(14, 20)
    /** `.footnote`: 13/18 (desktop `text-12`, 13 px). */
    val footnote = style(13, 18)
    /** `.caption` (caption1): 12/16. */
    val caption1 = style(12, 16)
    /** `.caption2`: 11/13. */
    val caption2 = style(11, 13)

    /** Material 3 type roles mapped onto the text styles. */
    val typography: Typography = Typography(
        displayLarge = largeTitle,
        displayMedium = largeTitle,
        displaySmall = title1,
        headlineLarge = title1,
        headlineMedium = title2,
        headlineSmall = title3,
        titleLarge = title3,
        titleMedium = headline,
        titleSmall = subheadline.copy(fontWeight = FontWeight.Medium),
        bodyLarge = body,
        bodyMedium = subheadline,
        bodySmall = footnote,
        labelLarge = subheadline.copy(fontWeight = FontWeight.Medium),
        labelMedium = caption1.copy(fontWeight = FontWeight.Medium),
        labelSmall = caption2.copy(fontWeight = FontWeight.Medium),
    )

    companion object {
        val Default = OpenCodeTextScale(OpenCodeFonts.defaultUIFont, OpenCodeFonts.defaultCodeFont)

        fun forFonts(uiFont: AppUIFont, codeFont: AppCodeFont): OpenCodeTextScale =
            OpenCodeTextScale(OpenCodeFonts.uiFamily(uiFont), OpenCodeFonts.codeFamily(codeFont))
    }
}

/** The current theme's type scale and fonts. */
val LocalOpenCodeTextStyles = staticCompositionLocalOf { OpenCodeTextScale.Default }

/** The text styles under Dynamic Type names, sized to the desktop scale. */
object OpenCodeTextStyles {
    val largeTitle: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.largeTitle
    val title1: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.title1
    val title2: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.title2
    val title3: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.title3
    val headline: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.headline
    val body: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.body
    val callout: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.callout
    val subheadline: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.subheadline
    val footnote: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.footnote
    val caption1: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.caption1
    val caption2: TextStyle @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.caption2
}

/** Material 3 type roles mapped onto the current [OpenCodeTextScale]. */
val OpenCodeTypography: Typography
    @Composable @ReadOnlyComposable get() = LocalOpenCodeTextStyles.current.typography
