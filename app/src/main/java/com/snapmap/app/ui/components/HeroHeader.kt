package com.snapmap.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Judul tab gaya web (mis. "Trip kamu 🎒"): teks Baloo besar warna tinta di atas kertas,
 * dengan subjudul kecil. [icon] dipertahankan agar pemanggil lama tetap kompatibel.
 */
@Composable
fun HeroHeader(
    title: String,
    subtitle: String,
    @Suppress("UNUSED_PARAMETER") icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontSize = 30.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
