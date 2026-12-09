package com.snapmap.app.ui.screens.trips

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snapmap.app.R
import androidx.compose.foundation.clickable
import com.snapmap.app.ui.theme.Lilac
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.ui.components.AnimatedHeroIcon
import com.snapmap.app.ui.components.HeroHeader
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.components.pressScale
import com.snapmap.app.ui.theme.SnapMapTheme
import com.snapmap.app.util.DateFormatter
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TripsScreen(
    onOpenTrip: (tripId: Long) -> Unit,
    onOpenPassport: () -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showStartDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TripCard?>(null) }
    var confirmEndFirst by remember { mutableStateOf(false) }
    var endActiveFirst by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val msgFailed = stringResource(R.string.trip_start_failed)
    val msgActive = stringResource(R.string.trip_active_exists)

    LaunchedEffect(Unit) {
        viewModel.events.collect { e ->
            when (e) {
                is TripsEvent.Started -> onOpenTrip(e.tripId)
                is TripsEvent.ActiveExists -> snackbar.showSnackbar(String.format(msgActive, e.title))
                TripsEvent.Failed -> snackbar.showSnackbar(msgFailed)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                HeroHeader(
                    title = stringResource(R.string.trips_header_title),
                    subtitle = stringResource(R.string.trips_header_subtitle),
                    icon = Icons.Filled.Luggage,
                )
            }
            // Tombol "＋ Mulai trip baru" selalu ada (sama dengan web)
            item(key = "start") {
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .height(52.dp)
                        .pressScale(interaction, 0.96f)
                        .doodle(RoundedCornerShape(16.dp))
                        .background(Lilac, RoundedCornerShape(16.dp))
                        .clickable(interactionSource = interaction, indication = null) {
                            if (state.hasActiveTrip) confirmEndFirst = true else showStartDialog = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("＋ " + stringResource(R.string.trip_start_new), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
            item(key = "passport") {
                StaggeredItem(0, Modifier.padding(horizontal = 20.dp)) {
                    PassportCard(state.stampCount, state.landmarkCount, onOpenPassport)
                }
            }
            if (!state.isLoading && state.trips.isEmpty()) {
                item(key = "empty") {
                    StaggeredItem(1, Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) { EmptyTrips() }
                }
            }
            itemsIndexed(state.trips, key = { _, t -> t.trip.id }) { index, card ->
                StaggeredItem(index + 1, Modifier.padding(horizontal = 20.dp)) {
                    SwipeableTripCard(
                        card = card,
                        onClick = { onOpenTrip(card.trip.id) },
                        onDeleteRequest = { pendingDelete = card },
                    )
                }
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }

    if (confirmEndFirst) {
        val active = state.trips.firstOrNull { it.isActive }
        AlertDialog(
            onDismissRequest = { confirmEndFirst = false },
            title = { Text(stringResource(R.string.trip_active_confirm_title)) },
            text = { Text(stringResource(R.string.trip_active_confirm_body, active?.trip?.title ?: "")) },
            confirmButton = {
                TextButton(onClick = { confirmEndFirst = false; endActiveFirst = true; showStartDialog = true }) {
                    Text(stringResource(R.string.trip_active_confirm_ok))
                }
            },
            dismissButton = { TextButton(onClick = { confirmEndFirst = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showStartDialog) {
        StartTripDialog(
            onDismiss = { showStartDialog = false; endActiveFirst = false },
            onStart = { title, desc ->
                showStartDialog = false
                viewModel.startTrip(title, desc, endActiveFirst)
                endActiveFirst = false
            },
        )
    }

    pendingDelete?.let { card ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.trip_delete_title)) },
            text = { Text(stringResource(R.string.trip_delete_body, card.trip.title)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(card.trip)
                    pendingDelete = null
                }) { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun PassportCard(collected: Int, total: Int, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier.doodle(RoundedCornerShape(24.dp))
            .fillMaxWidth()
            .pressScale(interaction),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🛂", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.passport_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.passport_progress, collected, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else collected / total.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun SwipeableTripCard(card: TripCard, onClick: () -> Unit, onDeleteRequest: () -> Unit) {
    val scope = rememberCoroutineScope()
    val dismissState = rememberSwipeToDismissBoxState()
    // Geser ke kiri → minta konfirmasi hapus, lalu kartu kembali ke posisi semula
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onDeleteRequest()
            scope.launch { dismissState.reset() }
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val color by animateColorAsState(
                if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.errorContainer,
                label = "swipeBg",
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(color)
                    .padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, stringResource(R.string.detail_delete), tint = Color.White) }
        },
    ) {
        TripCardView(card, onClick)
    }
}

@Composable
private fun TripCardView(card: TripCard, onClick: () -> Unit) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier.doodle(RoundedCornerShape(24.dp))
            .fillMaxWidth()
            .pressScale(interaction),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(Brush.linearGradient(SnapMapTheme.extraColors.heroGradient))
        ) {
            if (card.coverPath != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(File(card.coverPath)).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Filled.Luggage, null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(56.dp),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
            )
            if (card.isActive) ActiveBadge(Modifier.align(Alignment.TopStart).padding(12.dp))
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Text(
                    card.trip.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    DateFormatter.range(card.trip.startTime, card.trip.endTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatPill(Icons.Filled.PhotoLibrary, stringResource(R.string.trip_photo_count, card.photoCount))
            StatPill(Icons.AutoMirrored.Filled.DirectionsWalk, stringResource(R.string.trip_steps, card.trip.totalSteps))
            if (card.trip.aiSummary != null) StatPill(Icons.Filled.Verified, stringResource(R.string.trip_has_story))
        }
    }
}

/** Badge "AKTIF" dengan titik yang berdenyut. */
@Composable
fun ActiveBadge(modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "active").animateFloat(
        0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dot",
    )
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondary) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = pulse }
                    .background(Color.White, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.trip_active_badge),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondary,
            )
        }
    }
}

@Composable
private fun StatPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyTrips() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedHeroIcon(icon = Icons.Filled.Luggage)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.trip_empty_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.trip_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
fun StartTripDialog(
    onDismiss: () -> Unit,
    onStart: (title: String, description: String) -> Unit,
    initialTitle: String = "",
    initialDescription: String = "",
    titleRes: Int = R.string.trip_start_dialog_title,
    confirmRes: Int = R.string.trip_start,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var desc by remember { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text(stringResource(R.string.trip_name_label)) },
                    placeholder = { Text(stringResource(R.string.trip_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(300) },
                    label = { Text(stringResource(R.string.trip_desc_label)) },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(title.trim(), desc.trim()) }, enabled = title.isNotBlank()) {
                Text(stringResource(confirmRes))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
