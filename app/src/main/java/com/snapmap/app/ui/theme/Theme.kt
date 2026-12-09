package com.snapmap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Terang = gaya kartun doodle web: hot pink, lilac, tinta #5A2346 di atas kertas #FFF5F9
private val LightColors = lightColorScheme(
    primary = HotPink,
    onPrimary = Color.White,
    primaryContainer = SoftPink,
    onPrimaryContainer = Ink,
    secondary = Lilac,
    onSecondary = Color.White,
    secondaryContainer = LilacSoft,
    onSecondaryContainer = Ink,
    tertiary = Pink,
    onTertiary = Color.White,
    background = Blush50,
    onBackground = Ink,
    surface = Blush50,
    onSurface = Ink,
    surfaceVariant = Color(0xFFFFE4EF),
    onSurfaceVariant = Blush500,
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White,
    outline = Ink,
    outlineVariant = Color(0x405A2346),
    error = ErrorRed,
)

private val DarkColors = darkColorScheme(
    primary = Berry200,
    onPrimary = Berry900,
    primaryContainer = BerryDeep,
    onPrimaryContainer = Berry50,
    secondary = Rose300,
    onSecondary = Berry900,
    secondaryContainer = Rose900,
    onSecondaryContainer = Rose100,
    tertiary = Rose300,
    background = Plum900,
    onBackground = Blush100,
    surface = Plum900,
    onSurface = Blush100,
    surfaceVariant = Plum800,
    onSurfaceVariant = Blush200,
    surfaceContainer = Plum800,
    outline = Blush500,
    error = ErrorRedLight,
)

// Sudut bulat besar ala stiker (sama dengan web: tombol 16, kartu 22, sheet 26)
private val SnapMapShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

/** Warna tambahan di luar skema Material (gradien header, ilustrasi peta). */
@Immutable
data class SnapMapExtraColors(
    val heroGradient: List<Color>,
    val onHero: Color,
    val mapLand: Color,
    val mapBlock: Color,
    val mapRoad: Color,
    val mapWater: Color,
    val mapPark: Color,
)

private val LightExtra = SnapMapExtraColors(
    heroGradient = HeroLight, onHero = Color.White,
    mapLand = MapLandLight, mapBlock = MapBlockLight, mapRoad = MapRoadLight,
    mapWater = MapWaterLight, mapPark = MapParkLight,
)

private val DarkExtra = SnapMapExtraColors(
    heroGradient = HeroDark, onHero = Color.White,
    mapLand = MapLandDark, mapBlock = MapBlockDark, mapRoad = MapRoadDark,
    mapWater = MapWaterDark, mapPark = MapParkDark,
)

val LocalSnapMapColors = staticCompositionLocalOf { LightExtra }

/** Akses singkat: `SnapMapTheme.extraColors.heroGradient`. */
object SnapMapTheme {
    val extraColors: SnapMapExtraColors
        @Composable get() = LocalSnapMapColors.current
}

/**
 * Tema SnapMap. Dynamic color sengaja TIDAK dipakai agar identitas warna konsisten.
 * Parameter [darkTheme] nantinya diisi dari pengaturan tema (Terang/Gelap/Sistem/Otomatis) di Fase 5/8.
 */
@Composable
fun SnapMapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSnapMapColors provides if (darkTheme) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = SnapMapTypography,
            shapes = SnapMapShapes,
            content = content,
        )
    }
}
