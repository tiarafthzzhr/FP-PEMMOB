package com.snapmap.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.snapmap.app.R

/** Gaya kartun doodle (sama dengan versi web): judul Baloo 2, isi Nunito. */
val Baloo = FontFamily(Font(R.font.baloo2_extrabold, FontWeight.ExtraBold))
val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private val base = Typography()
private fun TextStyle.baloo() = copy(fontFamily = Baloo, fontWeight = FontWeight.ExtraBold)
private fun TextStyle.nunito(w: FontWeight = FontWeight.Normal) = copy(fontFamily = Nunito, fontWeight = w)

val SnapMapTypography = Typography(
    displayLarge = base.displayLarge.baloo(),
    displayMedium = base.displayMedium.baloo(),
    displaySmall = base.displaySmall.baloo(),
    headlineLarge = base.headlineLarge.baloo(),
    headlineMedium = base.headlineMedium.baloo(),
    headlineSmall = base.headlineSmall.baloo(),
    titleLarge = base.titleLarge.baloo(),
    titleMedium = base.titleMedium.baloo(),
    titleSmall = base.titleSmall.baloo(),
    bodyLarge = base.bodyLarge.nunito(FontWeight.Bold),
    bodyMedium = base.bodyMedium.nunito(FontWeight.Bold),
    bodySmall = base.bodySmall.nunito(FontWeight.Bold),
    labelLarge = base.labelLarge.baloo(),
    labelMedium = base.labelMedium.baloo(),
    labelSmall = base.labelSmall.baloo(),
)
