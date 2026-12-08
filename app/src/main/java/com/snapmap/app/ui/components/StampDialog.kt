package com.snapmap.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.snapmap.app.R
import com.snapmap.app.data.repository.Landmark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dialog "Stempel baru!": cap jatuh dari atas (besar → normal, sedikit miring) disertai getar,
 * seperti petugas imigrasi mencap paspor.
 */
@Composable
fun StampDialog(stamps: List<Landmark>, onDismiss: () -> Unit) {
    if (stamps.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val scale = remember { Animatable(2.6f) }
    val alpha = remember { Animatable(0f) }
    val rotation = remember { Animatable(-30f) }

    LaunchedEffect(Unit) {
        delay(200)
        launch { alpha.animateTo(1f, tween(150)) }
        launch { rotation.animateTo(-12f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.stamp_new_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(20.dp))
                val color = MaterialTheme.colorScheme.secondary
                Box(
                    Modifier
                        .size(170.dp)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                            rotationZ = rotation.value
                            this.alpha = alpha.value
                        }
                        .border(4.dp, color, CircleShape)
                        .padding(8.dp)
                        .border(1.5.dp, color.copy(alpha = 0.7f), CircleShape)
                        .background(color.copy(alpha = 0.08f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("★ SURABAYA ★", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Black)
                        Text(
                            stamps.first().name,
                            style = MaterialTheme.typography.titleMedium,
                            color = color,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        Text("SNAPMAP", style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    stamps.first().story,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stamps.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.stamp_more, stamps.size - 1, stamps.drop(1).joinToString { it.name }),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.stamp_ok))
                }
            }
        }
    }
}
