package com.snapmap.app.ui.screens.passport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.snapmap.app.R
import com.snapmap.app.data.repository.Landmark
import com.snapmap.app.data.repository.StampRepository
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.theme.SnapMapTheme
import com.snapmap.app.util.DateFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class PassportEntry(val landmark: Landmark, val collectedAt: Long?)

data class PassportUiState(
    val isLoading: Boolean = true,
    val entries: List<PassportEntry> = emptyList(),
) {
    val collected: Int get() = entries.count { it.collectedAt != null }
}

@HiltViewModel
class PassportViewModel @Inject constructor(stampRepository: StampRepository) : ViewModel() {
    val uiState: StateFlow<PassportUiState> = combine(
        flow { emit(stampRepository.allLandmarks()) },
        stampRepository.observeCollected(),
    ) { landmarks, stamps ->
        val byId = stamps.associateBy { it.landmarkId }
        PassportUiState(
            isLoading = false,
            // Yang sudah dicap tampil lebih dulu
            entries = landmarks.map { PassportEntry(it, byId[it.id]?.collectedAt) }
                .sortedWith(compareBy({ it.collectedAt == null }, { it.collectedAt ?: 0L })),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PassportUiState())
}

/** Koleksi Stempel Paspor Surabaya: grid landmark, yang sudah dikunjungi tampil berwarna. */
@Composable
fun PassportScreen(onBack: () -> Unit, viewModel: PassportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<PassportEntry?>(null) }
    val total = state.entries.size

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(Brush.linearGradient(SnapMapTheme.extraColors.heroGradient))
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = Color.White)
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("🛂 " + stringResource(R.string.passport_title), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.passport_subtitle), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.passport_progress, state.collected, total),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else state.collected / total.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = Color.White.copy(alpha = 0.3f),
                    )
                }
            }
        }
        itemsIndexed(state.entries, key = { _, e -> e.landmark.id }) { index, entry ->
            StaggeredItem(index % 12) {
                Box(Modifier.padding(start = if (index % 3 == 0) 16.dp else 0.dp, end = if (index % 3 == 2) 16.dp else 0.dp)) {
                    StampTile(entry, index) { opened = entry }
                }
            }
        }
    }

    opened?.let { entry ->
        AlertDialog(
            onDismissRequest = { opened = null },
            icon = { Text(if (entry.collectedAt != null) "🏅" else "🔒", style = MaterialTheme.typography.headlineMedium) },
            title = { Text(entry.landmark.name) },
            text = {
                Column {
                    Text(entry.landmark.story)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        entry.collectedAt?.let { stringResource(R.string.passport_collected_on, DateFormatter.date(it)) }
                            ?: stringResource(R.string.passport_locked_hint),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { opened = null }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

/** Satu stempel: lingkaran bergaris putus-putus, sedikit miring seperti cap sungguhan. */
@Composable
private fun StampTile(entry: PassportEntry, index: Int, onClick: () -> Unit) {
    val collected = entry.collectedAt != null
    val palette = listOf(Color(0xFF0F766E), Color(0xFFF97316), Color(0xFF7C3AED), Color(0xFFDC2626), Color(0xFF2563EB))
    val color = if (collected) palette[index % palette.size] else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .rotate(if (collected) ((index * 37) % 21 - 10).toFloat() else 0f)
                .border(3.dp, color, CircleShape)
                .padding(5.dp)
                .border(1.dp, color.copy(alpha = 0.6f), CircleShape)
                .background(color.copy(alpha = if (collected) 0.1f else 0.04f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (collected) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SBY", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Black)
                    Text(
                        entry.landmark.name.take(14),
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Text(DateFormatter.date(entry.collectedAt!!), style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f))
                }
            } else {
                Text("?", style = MaterialTheme.typography.headlineMedium, color = color)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.landmark.name,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            color = if (collected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
