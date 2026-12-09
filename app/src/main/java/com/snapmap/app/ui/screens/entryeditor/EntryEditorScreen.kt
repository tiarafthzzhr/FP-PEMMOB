package com.snapmap.app.ui.screens.entryeditor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.WrongLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.entity.isActive
import com.snapmap.app.ui.components.StampDialog
import com.snapmap.app.ui.components.messageRes
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.components.pressScale
import com.snapmap.app.ui.components.shimmer
import com.snapmap.app.util.DateFormatter
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.roundToInt

@Composable
fun EntryEditorScreen(
    pickedLocationFlow: StateFlow<DoubleArray?>,
    onPickedLocationConsumed: () -> Unit,
    onPickOnMap: (lat: Double?, lng: Double?) -> Unit,
    onSaved: (placeName: String?) -> Unit,
    onClose: () -> Unit,
    viewModel: EntryEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDiscard by remember { mutableStateOf(false) }
    // Stempel baru ditampilkan dulu sebelum kembali ke peta
    var pendingSaved by remember { mutableStateOf<EditorEvent.Saved?>(null) }

    val msgLocation = stringResource(R.string.editor_location_failed)
    val msgSave = stringResource(R.string.editor_save_failed)
    val msgPhoto = stringResource(R.string.editor_photo_required)
    val msgCaptionDone = stringResource(R.string.editor_ai_done)
    val msgUndo = stringResource(R.string.action_undo)
    val context = LocalContext.current

    // Hasil dari Pemilih Lokasi
    val picked by pickedLocationFlow.collectAsStateWithLifecycle()
    LaunchedEffect(picked) {
        val p = picked ?: return@LaunchedEffect
        if (p.size == 2) viewModel.setManualLocation(p[0], p[1])
        onPickedLocationConsumed()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is EditorEvent.Saved ->
                    if (event.newStamps.isEmpty()) onSaved(event.placeName) else pendingSaved = event
                EditorEvent.Closed -> onClose()
                is EditorEvent.CaptionApplied -> {
                    val result = snackbarHostState.showSnackbar(msgCaptionDone, actionLabel = msgUndo, duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoCaption(event.previousTitle, event.previousNote)
                }
                is EditorEvent.AiFailed -> snackbarHostState.showSnackbar(context.getString(event.error.messageRes()))
                is EditorEvent.Message -> snackbarHostState.showSnackbar(
                    when (event.text) {
                        MessageType.LOCATION_FAILED -> msgLocation
                        MessageType.SAVE_FAILED -> msgSave
                        MessageType.PHOTO_REQUIRED -> msgPhoto
                    }
                )
            }
        }
    }

    // Batal: entri baru selalu dikonfirmasi (file akan dihapus); edit hanya jika ada perubahan
    val needsConfirm = state.isNew || state.isDirty
    fun requestClose() = if (needsConfirm) confirmDiscard = true else onClose()
    BackHandler { requestClose() }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(bottom = 96.dp)
        ) {
            PhotoHeader(photoPath = state.photoPath, onBack = ::requestClose, isNew = state.isNew)
            MetadataChips(state)

            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(Modifier.height(4.dp))
                StaggeredItem(0) {
                    InfoCard(
                        state = state,
                        onUseCurrentLocation = viewModel::useCurrentLocation,
                        onPickOnMap = { onPickOnMap(state.latitude, state.longitude) },
                    )
                }

                if (state.trips.isNotEmpty()) {
                    StaggeredItem(1) {
                        TripSelector(trips = state.trips, selectedId = state.selectedTripId, onSelect = viewModel::onTripSelect)
                    }
                }

                StaggeredItem(2) {
                    AiCaptionButton(
                        isLoading = state.isGeneratingCaption,
                        enabled = !state.photoMissing && !state.isLoading,
                        onClick = viewModel::generateCaption,
                    )
                }
                StaggeredItem(2) {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = viewModel::onTitleChange,
                        label = { Text(stringResource(R.string.editor_title_label)) },
                        placeholder = { Text(stringResource(R.string.editor_title_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                StaggeredItem(3) {
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = viewModel::onNoteChange,
                        label = { Text(stringResource(R.string.editor_note_label)) },
                        placeholder = { Text(stringResource(R.string.editor_note_hint)) },
                        minLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                StaggeredItem(4) {
                    TagSection(
                        tags = state.tags,
                        isLabeling = state.isLabeling,
                        onAdd = viewModel::addTag,
                        onRemove = viewModel::removeTag,
                    )
                }
                StaggeredItem(5) {
                    Column {
                        Text(stringResource(R.string.editor_mood_label), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        MoodPicker(selected = state.mood, onSelect = viewModel::onMoodSelect)
                    }
                }
            }
        }

        // Tombol simpan melayang di bawah
        SaveBar(
            isSaving = state.isSaving,
            enabled = !state.isLoading && !state.photoMissing,
            onSave = viewModel::save,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        SnackbarHost(
            snackbarHostState,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 88.dp),
        )
    }

    pendingSaved?.let { saved ->
        StampDialog(stamps = saved.newStamps, onDismiss = {
            pendingSaved = null
            onSaved(saved.placeName)
        })
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(if (state.isNew) R.string.editor_discard_title else R.string.editor_discard_edit_title)) },
            text = { Text(stringResource(if (state.isNew) R.string.editor_discard_body else R.string.editor_discard_edit_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discard()
                }) { Text(stringResource(R.string.editor_discard_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.editor_keep_editing)) }
            },
        )
    }
}

@Composable
private fun PhotoHeader(photoPath: String?, onBack: () -> Unit, isNew: Boolean) {
    val context = LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (photoPath != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(File(photoPath)).crossfade(true).build(),
                contentDescription = stringResource(R.string.editor_photo_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Scrim atas agar tombol & status bar terbaca
        Box(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)))
        )
        Row(
            Modifier
                .statusBarsPadding()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.4f),
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (isNew) R.string.editor_new_title else R.string.editor_edit_title),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** Info otomatis (read-only): nama tempat, koordinat, waktu. */
@Composable
private fun InfoCard(state: EntryEditorUiState, onUseCurrentLocation: () -> Unit, onPickOnMap: () -> Unit) {
    Card(
        modifier = Modifier.doodle(RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.hasLocation) {
                InfoRow(icon = Icons.Filled.Place, tint = MaterialTheme.colorScheme.secondary) {
                    AnimatedContent(
                        targetState = state.isGeocoding,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "place",
                    ) { loading ->
                        if (loading) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .shimmer()
                            )
                        } else {
                            Text(
                                state.placeName ?: stringResource(R.string.editor_place_unknown),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    Text(
                        buildString {
                            append(DateFormatter.coordinates(state.latitude!!, state.longitude!!))
                            state.accuracyMeters?.let { append("  •  ±${it.roundToInt()} m") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onPickOnMap, contentPadding = PaddingValues(0.dp)) {
                        Icon(Icons.Filled.EditLocationAlt, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.editor_pick_on_map), style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                InfoRow(icon = Icons.Filled.WrongLocation, tint = MaterialTheme.colorScheme.error) {
                    Text(stringResource(R.string.editor_no_location), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = onUseCurrentLocation, enabled = !state.isLocating) {
                        if (state.isLocating) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.MyLocation, null, Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.editor_use_current_location))
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onPickOnMap) {
                        Icon(Icons.Filled.EditLocationAlt, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.editor_pick_on_map))
                    }
                }
            }
            if (state.takenAt > 0) {
                InfoRow(icon = Icons.Filled.AccessTime, tint = MaterialTheme.colorScheme.primary) {
                    Text(DateFormatter.full(state.takenAt), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(36.dp)
                .background(tint.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { content() }
    }
}

/** Dropdown pilihan trip; default trip aktif untuk entri baru. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripSelector(trips: List<TripEntity>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val noneLabel = stringResource(R.string.editor_no_trip)
    val selected = trips.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.let { if (it.isActive) "${it.title} • ${stringResource(R.string.trip_active_badge)}" else it.title } ?: noneLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.editor_trip_label)) },
            leadingIcon = { Icon(Icons.Filled.Luggage, null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(noneLabel) }, onClick = { onSelect(null); expanded = false })
            trips.forEach { trip ->
                DropdownMenuItem(
                    text = { Text(if (trip.isActive) "${trip.title} • ${stringResource(R.string.trip_active_badge)}" else trip.title) },
                    onClick = { onSelect(trip.id); expanded = false },
                )
            }
        }
    }
}

/** Pilihan mood berupa emoji yang membal saat dipilih. */
@Composable
private fun MoodPicker(selected: Mood?, onSelect: (Mood) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Mood.entries.forEach { mood ->
            val isSelected = mood == selected
            val scale by animateFloatAsState(
                if (isSelected) 1.15f else 1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "moodScale",
            )
            val bg by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                label = "moodBg",
            )
            val borderColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                label = "moodBorder",
            )
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .pressScale(interaction, 0.9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(2.dp, borderColor, RoundedCornerShape(18.dp))
                    .clickable(interactionSource = interaction, indication = null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(mood)
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    mood.emoji,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(mood.labelRes()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun SaveBar(isSaving: Boolean, enabled: Boolean, onSave: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Button(
            onClick = onSave,
            enabled = enabled && !isSaving,
            interactionSource = interaction,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .pressScale(interaction),
        ) {
            AnimatedVisibility(visible = isSaving) {
                CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            }
            AnimatedVisibility(visible = !isSaving) {
                Icon(Icons.Filled.Check, null)
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.editor_save), style = MaterialTheme.typography.titleMedium)
        }
    }
}

fun Mood.labelRes(): Int = when (this) {
    Mood.SENANG -> R.string.mood_senang
    Mood.SANTAI -> R.string.mood_santai
    Mood.TAKJUB -> R.string.mood_takjub
    Mood.LELAH -> R.string.mood_lelah
    Mood.SEDIH -> R.string.mood_sedih
}

/**
 * Chip metadata yang "meletup" satu per satu setelah foto diambil:
 * 📍 tempat · 🧭 arah hadap · ☀️ kondisi cahaya. Menunjukkan sensor apa saja yang bekerja saat shutter ditekan.
 */
@Composable
private fun MetadataChips(state: EntryEditorUiState) {
    val chips = buildList {
        state.placeName?.let { add(stringResource(R.string.chip_place, it.substringBefore(","))) }
        state.azimuthDegrees?.let { add(stringResource(R.string.chip_direction, com.snapmap.app.util.DirectionUtil.format(it))) }
        state.tags.firstOrNull()?.let { add(stringResource(R.string.chip_tag, it.name)) }
        state.lightLevel?.let {
            add(stringResource(R.string.chip_light, stringResource(when (it) {
                com.snapmap.app.util.ExposureUtil.LightLevel.DIM -> R.string.light_short_dim
                com.snapmap.app.util.ExposureUtil.LightLevel.NORMAL -> R.string.light_short_normal
                com.snapmap.app.util.ExposureUtil.LightLevel.BRIGHT -> R.string.light_short_bright
            })))
        }
    }
    if (chips.isEmpty()) return
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(chips.size, key = { chips[it].take(3) + it }) { index ->
            PopInChip(chips[index], index)
        }
    }
}

@Composable
private fun PopInChip(text: String, index: Int) {
    val scale = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(250L + index * 180L)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceIn(0f, 1f) },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** Tag AI (✨, dengan shimmer saat proses) + input tag manual. Semua tag bisa dihapus. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TagSection(
    tags: List<com.snapmap.app.data.repository.TagInput>,
    isLabeling: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.editor_tags_label), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            AnimatedVisibility(visible = isLabeling) {
                Text(
                    stringResource(R.string.editor_ai_labeling),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tags.forEachIndexed { index, tag ->
                key(tag.name) {
                    PopInTagChip(tag, index) { onRemove(tag.name) }
                }
            }
            if (isLabeling) {
                repeat(3) {
                    Box(
                        Modifier
                            .width(listOf(72, 96, 64)[it].dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(50))
                            .shimmer()
                    )
                }
            }
        }
        if (!isLabeling && tags.isEmpty()) {
            Text(
                stringResource(R.string.editor_no_tags),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.take(30) },
            placeholder = { Text(stringResource(R.string.editor_add_tag_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onAdd(input); input = "" }),
            trailingIcon = {
                IconButton(onClick = { onAdd(input); input = "" }, enabled = input.isNotBlank()) {
                    Icon(Icons.Filled.Add, stringResource(R.string.editor_add_tag))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PopInTagChip(tag: com.snapmap.app.data.repository.TagInput, index: Int, onRemove: () -> Unit) {
    val scale = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * 90L)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    androidx.compose.material3.InputChip(
        selected = tag.isAiGenerated,
        onClick = onRemove,
        label = { Text(if (tag.isAiGenerated) "✨ ${tag.name}" else tag.name) },
        trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.editor_remove_tag), Modifier.size(16.dp)) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
    )
}

/** Tombol "✨ Buatkan dengan AI" bergradien; teks berubah + shimmer saat Gemini bekerja. */
@Composable
private fun AiCaptionButton(isLoading: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val gradient = Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressScale(interaction, 0.97f)
            .clip(RoundedCornerShape(16.dp))
            .background(gradient)
            .then(if (isLoading) Modifier.shimmer() else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled && !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(Icons.Filled.AutoAwesome, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (isLoading) R.string.editor_ai_generating else R.string.editor_ai_button),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}
