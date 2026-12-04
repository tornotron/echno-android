package org.echno.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.echno.R

/**
 * Echno Serif: Merriweather Italic (Light), cut down to Latin and renamed because "Merriweather"
 * is a Reserved Font Name under its SIL Open Font License. Licence: assets/licenses/echno_serif_OFL.txt.
 */
val EchnoSerif = FontFamily(
    Font(R.font.echno_serif_italic, weight = FontWeight.Light, style = FontStyle.Italic)
)

// Atkinson Hyperlegible Next is a variable font: one file holds every weight, and each Font below
// picks a point on the weight axis. SIL Open Font License with no reserved names, bundled unmodified.
// Licence: assets/licenses/atkinson_hyperlegible_next_OFL.txt.

@OptIn(ExperimentalTextApi::class)
private fun atkinson(weight: FontWeight) = Font(
    R.font.atkinson_hyperlegible_next,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

val Atkinson = FontFamily(atkinson(FontWeight.Normal), atkinson(FontWeight.Medium), atkinson(FontWeight.Bold))

/**
 * Page titles ("Projects", "Profile") are set in the system serif, Noto Serif on Android, so they
 * read as the title of the page and nothing else does. Nothing to bundle: every device has it.
 */
private val TitleSerif = FontFamily.Serif

/** Brand tagline ("Where Construction Meets Intelligent Management"). Taglines and welcome lines only. */
val TaglineTextStyle = TextStyle(
    fontFamily = EchnoSerif,
    fontWeight = FontWeight.Light,
    fontStyle = FontStyle.Italic,
    fontSize = 17.sp,
    lineHeight = 26.sp
)

private fun serif(size: Int, line: Int, tracking: Double = -0.01) = TextStyle(
    fontFamily = TitleSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em
)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Atkinson,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp
)

// Display and headline styles are the serif page titles; titles and everything below are Atkinson.
// Body text is 17sp and nothing is smaller than 14sp, so text stays readable at arm's length on site.
val Typography = Typography(
    displayLarge = serif(56, 62, tracking = -0.02),
    displayMedium = serif(40, 46, tracking = -0.02),
    displaySmall = serif(34, 40),
    headlineLarge = serif(36, 42),
    headlineMedium = serif(32, 38),
    headlineSmall = serif(28, 34),
    titleLarge = sans(22, 28, weight = FontWeight.Bold),
    titleMedium = sans(20, 26, weight = FontWeight.Bold),
    titleSmall = sans(17, 24, weight = FontWeight.Bold),
    bodyLarge = sans(17, 26),
    bodyMedium = sans(15, 22),
    bodySmall = sans(14, 20),
    labelLarge = sans(17, 24, weight = FontWeight.Bold),
    labelMedium = sans(15, 20, weight = FontWeight.Bold),
    labelSmall = sans(14, 20, weight = FontWeight.Medium)
)
