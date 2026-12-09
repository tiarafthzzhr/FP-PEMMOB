package com.snapmap.app.ui.screens.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.domain.model.CaptionStyle
import com.snapmap.app.domain.model.ThemeMode
import com.snapmap.app.ui.components.HeroHeader
import com.snapmap.app.ui.components.SectionTitle
import com.snapmap.app.ui.components.StaggeredItem

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Hapus semua data: 2 langkah (dialog konfirmasi → ketik "HAPUS")
    var deleteStep by remember { mutableIntStateOf(0) }
    val msgSample = stringResource(R.string.settings_sample_done)
    val msgDeleted = stringResource(R.string.settings_delete_done)
    val msgFailed = stringResource(R.string.settings_action_failed)

    LaunchedEffect(Unit) {
        viewModel.events.collect {
            snackbar.showSnackbar(
                when (it) {
                    SettingsEvent.SampleCreated -> msgSample
                    SettingsEvent.DataDeleted -> msgDeleted
                    SettingsEvent.Failed -> msgFailed
                }
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "header") {
                HeroHeader(
                    title = stringResource(R.string.settings_header_title),
                    subtitle = stringResource(R.string.settings_header_subtitle),
                    icon = Icons.Filled.Settings,
                )
            }

            item(key = "general") {
                Section(0, stringResource(R.string.settings_section_general)) {
                    ToggleRow(Icons.Filled.Vibration, stringResource(R.string.teaser_settings_shake_title),
                        stringResource(R.string.teaser_settings_shake_desc), state.settings.shakeToSnap, viewModel::setShake)
                    HorizontalDivider()
                    ToggleRow(Icons.Filled.NotificationsActive, stringResource(R.string.teaser_settings_reminder_title),
                        stringResource(R.string.teaser_settings_reminder_desc), state.settings.newPlaceReminder, viewModel::setReminder)
                }
            }

            item(key = "theme") {
                Section(1, stringResource(R.string.settings_theme)) {
                    val modes = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM, ThemeMode.AUTO)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, mode ->
                            SegmentedButton(
                                selected = state.settings.themeMode == mode,
                                onClick = { viewModel.setTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                                enabled = mode != ThemeMode.AUTO || state.hasLightSensor,
                            ) { Text(stringResource(mode.labelRes()), maxLines = 1) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (state.hasLightSensor) R.string.settings_theme_auto_desc else R.string.settings_theme_auto_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "ai") {
                Section(2, stringResource(R.string.gemini_status_title)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (state.isGeminiKeyConfigured) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null,
                            tint = if (state.isGeminiKeyConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (state.isGeminiKeyConfigured) R.string.gemini_key_configured else R.string.gemini_key_missing),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(Icons.Filled.AutoAwesome, stringResource(R.string.settings_cloud_ai),
                        stringResource(R.string.settings_cloud_ai_desc), state.settings.cloudAiEnabled, viewModel::setCloudAi)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_caption_style), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    val styles = CaptionStyle.entries
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        styles.forEachIndexed { i, style ->
                            SegmentedButton(
                                selected = state.settings.captionStyle == style,
                                onClick = { viewModel.setCaptionStyle(style) },
                                shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                            ) { Text(stringResource(style.labelRes()), maxLines = 1) }
                        }
                    }
                }
            }

            item(key = "sensors") {
                Section(3, stringResource(R.string.teaser_settings_sensors_title)) {
                    state.sensors.forEach { sensor ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(sensor.nameRes), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                stringResource(if (sensor.available) R.string.sensor_available else R.string.sensor_unavailable),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (sensor.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            item(key = "data") {
                Section(4, stringResource(R.string.settings_section_data)) {
                    if (state.isDebug) {
                        FilledTonalButton(onClick = viewModel::createSampleData, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth()) {
                            if (state.isBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Science, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_sample_data))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(onClick = { deleteStep = 1 }, enabled = !state.isBusy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.DeleteForever, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_delete_all), color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            item(key = "about") {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.app_version, state.versionName), style = MaterialTheme.typography.labelLarge)
                    Text(
                        stringResource(R.string.settings_about),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    }

    when (deleteStep) {
        1 -> AlertDialog(
            onDismissRequest = { deleteStep = 0 },
            title = { Text(stringResource(R.string.settings_delete_title)) },
            text = { Text(stringResource(R.string.settings_delete_body)) },
            confirmButton = { TextButton(onClick = { deleteStep = 2 }) { Text(stringResource(R.string.onb_next), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteStep = 0 }) { Text(stringResource(R.string.action_cancel)) } },
        )
        2 -> {
            var typed by remember { mutableStateOf("") }
            val keyword = stringResource(R.string.settings_delete_keyword)
            AlertDialog(
                onDismissRequest = { deleteStep = 0 },
                title = { Text(stringResource(R.string.settings_delete_confirm_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.settings_delete_confirm_body, keyword))
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { deleteStep = 0; viewModel.deleteAll() },
                        enabled = typed.trim().equals(keyword, ignoreCase = true),
                    ) { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleteStep = 0 }) { Text(stringResource(R.string.action_cancel)) } },
            )
        }
    }
}

@Composable
private fun Section(index: Int, title: String, content: @Composable () -> Unit) {
    StaggeredItem(index, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        Card(
            modifier = Modifier.doodle(RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle(title)
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.AUTO -> R.string.theme_auto
}

private fun CaptionStyle.labelRes(): Int = when (this) {
    CaptionStyle.FORMAL -> R.string.caption_formal
    CaptionStyle.SANTAI -> R.string.caption_santai
    CaptionStyle.SUROBOYOAN -> R.string.caption_suroboyoan
}
