package com.snapmap.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.snapmap.app.ui.theme.SnapMapTheme

/**
 * Header gradien teal dengan sudut bawah membulat, lingkaran dekoratif,
 * dan ikon animasi di sisi kanan. Menjorok ke belakang status bar (edge-to-edge).
 */
@Composable
fun HeroHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val extra = SnapMapTheme.extraColors
    val accent = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(Brush.linearGradient(extra.heroGradient)),
    ) {
        // Lingkaran dekoratif transparan agar header tidak terasa datar
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.08f), radius = size.height * 0.9f, center = Offset(size.width * 0.95f, -size.height * 0.1f))
            drawCircle(Color.White.copy(alpha = 0.06f), radius = size.height * 0.45f, center = Offset(size.width * 0.1f, size.height * 1.05f))
            drawCircle(accent.copy(alpha = 0.35f), radius = 10.dp.toPx(), center = Offset(size.width * 0.62f, size.height * 0.3f))
            drawCircle(Color.White.copy(alpha = 0.5f), radius = 4.dp.toPx(), center = Offset(size.width * 0.55f, size.height * 0.78f))
        }
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = extra.onHero)
                Spacer(Modifier.height(6.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = extra.onHero.copy(alpha = 0.85f))
            }
            AnimatedHeroIcon(icon = icon)
        }
    }
}
