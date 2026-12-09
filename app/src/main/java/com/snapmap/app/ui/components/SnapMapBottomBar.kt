package com.snapmap.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapmap.app.ui.navigation.Screen
import com.snapmap.app.ui.navigation.TopLevelDestination
import com.snapmap.app.ui.theme.Pink

/** Emoji tab, sama dengan versi web. */
private fun TopLevelDestination.emoji(): String = when (screen) {
    Screen.Map -> "🗺️"
    Screen.Trips -> "🎒"
    Screen.Stats -> "📊"
    else -> "⚙️"
}

/**
 * Bottom navigation gaya kartun doodle (sama dengan web): garis atas tebal,
 * tab aktif = kotak pink bergaris tinta + bayangan tegas, sedikit terangkat.
 */
@Composable
fun SnapMapBottomBar(
    currentRoute: String?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = doodleInk()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind { drawLine(ink, Offset(0f, 0f), Offset(size.width, 0f), 3.dp.toPx()) }
            .navigationBarsPadding()
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TopLevelDestination.entries.forEach { destination ->
            BottomBarItem(
                destination = destination,
                selected = currentRoute == destination.screen.route,
                onClick = { onSelect(destination) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (selected) Pink else Color.Transparent, label = "tabBg")
    val lift by animateDpAsState(
        if (selected) (-2).dp else 0.dp,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "tabLift",
    )
    Box(
        modifier = modifier
            .height(54.dp)
            .offset(y = lift)
            .then(if (selected) Modifier.doodle(shape, shadow = 3.dp) else Modifier)
            .background(bg, shape)
            .pressScale(interaction, 0.92f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(destination.emoji(), fontSize = 20.sp, lineHeight = 22.sp)
            Text(
                stringResource(destination.labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
        }
    }
}
