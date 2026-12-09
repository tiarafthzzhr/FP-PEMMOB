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

private val LightColors = lightColorScheme(
    primary = Berry700,
    onPrimary = Color.White,
    primaryContainer = Berry50,
    onPrimaryContainer = Berry900,
    secondary = Rose500,
    onSecondary = Color.White,
    secondaryContainer = Rose100,
    onSecondaryContainer = Rose900,
    tertiary = Rose500,
    background = Blush50,
    onBackground = Berry900,
    surface = Blush50,
    onSurface = Berry900,
    surfaceVariant = Blush100,
    onSurfaceVariant = Blush700,
    surfaceContainer = Color.White,
    outline = Blush500,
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

// Sudut kartu membulat 16 dp (Bagian 12)
private val SnapMapShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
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
