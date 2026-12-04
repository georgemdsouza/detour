package com.georgedsouza.detour.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.georgedsouza.detour.R

// The look borrows from road signs: a detour is a diversion. Diversion yellow means one thing
// only, "a block is in force" (block screen, blocking status, lock strip), so it stays rare.
object Palette {
    val Asphalt = Color(0xFF22272B)
    val Chalk = Color(0xFFEEF1F0)
    val Plate = Color(0xFFFFFFFF)
    val Kerb = Color(0xFF66707A)
    val Hairline = Color(0xFFD3D9DC)
    val Diversion = Color(0xFFF5C400)
    val Signal = Color(0xFFB8321C)

    // Dark mode: night road.
    val Night = Color(0xFF16191C)
    val NightPlate = Color(0xFF20252A)
    val NightText = Color(0xFFE6EAEB)
    val NightKerb = Color(0xFF9AA3A9)
    val NightHairline = Color(0xFF343B41)
}

private val LightColors = lightColorScheme(
    primary = Palette.Asphalt,
    onPrimary = Palette.Plate,
    secondaryContainer = Color(0xFFDDE3E5),
    onSecondaryContainer = Palette.Asphalt,
    background = Palette.Chalk,
    onBackground = Palette.Asphalt,
    surface = Palette.Chalk,
    onSurface = Palette.Asphalt,
    surfaceVariant = Color(0xFFE2E7E8),
    onSurfaceVariant = Palette.Kerb,
    surfaceContainerLowest = Palette.Plate,
    surfaceContainerLow = Palette.Plate,
    surfaceContainer = Palette.Plate,
    surfaceContainerHigh = Palette.Plate,
    surfaceContainerHighest = Color(0xFFE2E7E8),
    outline = Color(0xFFA9B1B6),
    outlineVariant = Palette.Hairline,
    error = Palette.Signal,
    onError = Palette.Plate,
    errorContainer = Color(0xFFF6DCD6),
    onErrorContainer = Color(0xFF5C150A),
)

private val DarkColors = darkColorScheme(
    primary = Palette.NightText,
    onPrimary = Palette.Night,
    secondaryContainer = Color(0xFF2E353B),
    onSecondaryContainer = Palette.NightText,
    background = Palette.Night,
    onBackground = Palette.NightText,
    surface = Palette.Night,
    onSurface = Palette.NightText,
    surfaceVariant = Palette.NightPlate,
    onSurfaceVariant = Palette.NightKerb,
    surfaceContainerLowest = Palette.NightPlate,
    surfaceContainerLow = Palette.NightPlate,
    surfaceContainer = Palette.NightPlate,
    surfaceContainerHigh = Palette.NightPlate,
    surfaceContainerHighest = Color(0xFF2A3036),
    outline = Color(0xFF5A636A),
    outlineVariant = Palette.NightHairline,
    error = Color(0xFFF08A73),
    onError = Palette.Night,
)

// Overpass is a variable font, so each weight is the same file with a different setting.
private fun overpass(weight: FontWeight) =
    Font(R.font.overpass, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Overpass: drawn after the lettering on highway signs. Headings and status. */
val SignFont = FontFamily(
    overpass(FontWeight.Normal),
    overpass(FontWeight.SemiBold),
    overpass(FontWeight.Bold),
    overpass(FontWeight.ExtraBold),
)

/** Atkinson Hyperlegible: built for easy reading. Body text and buttons. */
val ReadingFont = FontFamily(
    Font(R.font.atkinson_regular, FontWeight.Normal),
    Font(R.font.atkinson_bold, FontWeight.Bold),
)

/** Overpass Mono: times and counts, so digits line up and don't jump as they tick. */
val TimeFont = FontFamily(
    Font(R.font.overpass_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.overpass_mono, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

private val DetourTypography = Typography(
    displayLarge = TextStyle(fontFamily = TimeFont, fontWeight = FontWeight.SemiBold, fontSize = 72.sp, lineHeight = 76.sp),
    headlineLarge = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = SignFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = ReadingFont, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = ReadingFont, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = ReadingFont, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = ReadingFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = ReadingFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = TimeFont, fontSize = 12.sp, lineHeight = 16.sp),
)

// Sign plates have small, even corners, not pills.
private val DetourShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun DetourTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = DetourTypography,
        shapes = DetourShapes,
        content = content,
    )
}
