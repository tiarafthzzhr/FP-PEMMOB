package com.snapmap.app.ui.screens.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.ui.components.AnimatedHeroIcon
import com.snapmap.app.ui.components.HeroHeader
import com.snapmap.app.ui.components.SectionTitle
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.util.DirectionUtil
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StatsScreen(onOpenPassport: () -> Unit = {}, viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "header") {
            HeroHeader(
                title = stringResource(R.string.stats_header_title),
                subtitle = stringResource(R.string.stats_header_subtitle),
                icon = Icons.Filled.BarChart,
            )
        }
        if (!state.isLoading && state.isEmpty) {
            item(key = "empty") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedHeroIcon(icon = Icons.Filled.BarChart)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.stats_empty_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.stats_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "totals") {
            StaggeredItem(0, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CountCard(Icons.Filled.PhotoLibrary, state.photoCount, stringResource(R.string.stats_photos), Modifier.weight(1f), Color(0xFFFFD6EA))
                        CountCard(Icons.Filled.Luggage, state.tripCount, stringResource(R.string.stats_trips), Modifier.weight(1f), Color(0xFFEADCFF))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CountCard(Icons.AutoMirrored.Filled.DirectionsWalk, state.totalSteps, stringResource(R.string.stats_steps), Modifier.weight(1f), Color(0xFFFFE4EF))
                        DistanceCard(state.distanceKm, Modifier.weight(1f), Color(0xFFC7D7FF))
                    }
                }
            }
        }

        item(key = "monthly") {
            StaggeredItem(1, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp)) {
                StatsCard(stringResource(R.string.stats_monthly_title)) { MonthlyBarChart(state.months) }
            }
        }

        item(key = "tags") {
            StaggeredItem(2, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                StatsCard(stringResource(R.string.stats_tags_title)) {
                    if (state.topTags.isEmpty()) {
                        Text(stringResource(R.string.stats_tags_empty), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val max = state.topTags.maxOf { it.photoCount }.coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.topTags.forEachIndexed { i, tag -> TagBar(i + 1, tag.name, tag.photoCount, tag.photoCount / max.toFloat()) }
                        }
                    }
                }
            }
        }

        item(key = "direction") {
            StaggeredItem(3, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                StatsCard(stringResource(R.string.stats_direction_title)) {
                    val fav = state.favoriteDirection
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CompassRose(state.directionCounts, Modifier.size(150.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(
                            if (fav == null) stringResource(R.string.stats_direction_empty)
                            else stringResource(R.string.stats_direction_fact, DirectionUtil.LABELS[fav]),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item(key = "passport") {
            StaggeredItem(4, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                Card(
                    modifier = Modifier.doodle(RoundedCornerShape(24.dp)),
                    onClick = onOpenPassport,
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(16.dp).fillMaxWidth()) {
                        Text("🛂 " + stringResource(R.string.passport_title), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.passport_progress, state.stampCount, state.landmarkCount), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        val progress by animateFloatAsState(
                            if (state.landmarkCount == 0) 0f else state.stampCount / state.landmarkCount.toFloat(),
                            tween(1200, easing = FastOutSlowInEasing), label = "passport",
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

/** Kartu angka dengan animasi menghitung naik dari 0. */
@Composable
private fun CountCard(icon: ImageVector, value: Int, label: String, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    var target by remember { mutableStateOf(0) }
    LaunchedEffect(value) { target = value }
    val animated by animateIntAsState(target, tween(1200, easing = FastOutSlowInEasing), label = "count")
    StatTile(icon, String.format(Locale.forLanguageTag("id-ID"), "%,d", animated), label, modifier, tint)
}

@Composable
private fun DistanceCard(km: Double, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(km) { target = km.toFloat() }
    val animated by animateFloatAsState(target, tween(1200, easing = FastOutSlowInEasing), label = "km")
    StatTile(Icons.Filled.Straighten, String.format(Locale.forLanguageTag("id-ID"), "%.1f km", animated), stringResource(R.string.stats_distance), modifier, tint)
}

@Composable
private fun StatTile(icon: ImageVector, value: String, label: String, modifier: Modifier, tint: Color = Color.Unspecified) {
    // Warna pastel seperti kartu KPI di versi web (mode gelap tetap pakai warna permukaan)
    val bg = if (tint != Color.Unspecified && !isSystemInDarkTheme()) tint else MaterialTheme.colorScheme.surfaceContainer
    Card(
        modifier = modifier.doodle(RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.doodle(RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            SectionTitle(title)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** Grafik batang foto per bulan (Canvas), batang tumbuh dari bawah saat muncul. */
@Composable
private fun MonthlyBarChart(months: List<MonthCount>) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(months) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val barColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.outlineVariant
    val max = (months.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    Column {
        // Angka di atas setiap batang (label langsung, tanpa sumbu Y)
        Row(Modifier.fillMaxWidth()) {
            months.forEach {
                Text(
                    if (it.count > 0) it.count.toString() else "",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val slot = size.width / months.size.coerceAtLeast(1)
            val barWidth = slot * 0.5f
            months.forEachIndexed { i, m ->
                val h = if (m.count == 0) 4.dp.toPx() else (size.height * m.count / max) * grow.value
                drawRoundRect(
                    color = if (m.count == 0) emptyColor else barColor,
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            months.forEach {
                Text(
                    it.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TagBar(rank: Int, name: String, count: Int, fraction: Float) {
    val animated by animateFloatAsState(fraction, tween(900, easing = FastOutSlowInEasing), label = "tagBar")
    Column {
        Row {
            Text("$rank. #$name", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.trip_photo_count, count), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animated.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }
    }
}

/** Mawar angin: panjang kelopak = jumlah foto ke arah itu; arah favorit diberi warna aksen. */
@Composable
private fun CompassRose(counts: List<Int>, modifier: Modifier = Modifier) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(counts) { grow.snapTo(0f); grow.animateTo(1f, tween(900)) }
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val favorite = counts.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(14.dp)) {
            val r = size.minDimension / 2f
            val c = center
            drawCircle(grid, r, c, style = Stroke(1.dp.toPx()))
            drawCircle(grid, r * 0.5f, c, style = Stroke(1.dp.toPx()))
            counts.forEachIndexed { i, count ->
                if (count == 0) return@forEachIndexed
                val len = r * (count / max.toFloat()) * grow.value
                val angle = Math.toRadians(i * 45.0 - 90)
                val half = Math.toRadians(16.0)
                val path = Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + (len * cos(angle - half)).toFloat(), c.y + (len * sin(angle - half)).toFloat())
                    lineTo(c.x + (len * cos(angle)).toFloat(), c.y + (len * sin(angle)).toFloat())
                    lineTo(c.x + (len * cos(angle + half)).toFloat(), c.y + (len * sin(angle + half)).toFloat())
                    close()
                }
                drawPath(path, if (i == favorite) accent else primary.copy(alpha = 0.6f))
            }
        }
        Text("U", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF4444), modifier = Modifier.align(Alignment.TopCenter))
        Text("S", style = MaterialTheme.typography.labelSmall, color = labelColor, modifier = Modifier.align(Alignment.BottomCenter))
        Text("B", style = MaterialTheme.typography.labelSmall, color = labelColor, modifier = Modifier.align(Alignment.CenterStart))
        Text("T", style = MaterialTheme.typography.labelSmall, color = labelColor, modifier = Modifier.align(Alignment.CenterEnd))
    }
}
