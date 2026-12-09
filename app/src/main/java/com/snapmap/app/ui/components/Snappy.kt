package com.snapmap.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snapmap.app.ui.theme.Ink

private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

/** Maskot Snappy (pin-kamera pink), digambar dari SVG yang sama dengan versi web. */
val SnappyVector: ImageVector by lazy {
    ImageVector.Builder("snappy", 74.dp, 84.dp, 74f, 84f).apply {
        fun p(d: String, fill: Color? = null, stroke: Boolean = true, w: Float = 3f, strokeColor: Color = Ink, alpha: Float = 1f) =
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = fill?.let { SolidColor(it) },
                fillAlpha = alpha,
                stroke = if (stroke) SolidColor(strokeColor) else null,
                strokeAlpha = alpha,
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        p("M19 80a18 3 0 1 0 36 0a18 3 0 1 0 -36 0", Color.Black, stroke = false, alpha = 0.2f)
        p("M27 70l-4 8M47 70l4 8")
        p("M37 76C20 58 8 46 8 31a29 29 0 0 1 58 0c0 15-12 27-29 45z", Color(0xFFFF6FAE))
        p("M16 22a24 24 0 0 1 14-12", strokeColor = Color.White, alpha = 0.7f)
        p("M50 8l-10-6v12zM50 8l10-6v12z", Color(0xFFFF3D8B))
        p(circle(50f, 8f, 3.5f), Color(0xFFFFC2DC))
        p(circle(37f, 31f, 15f), Color.White)
        p(circle(37f, 31f, 8f), Ink)
        p(circle(40f, 28f, 3f), Color.White, stroke = false)
        p("M26 18l-3-4M31 15l-1-4M37 14v-4", w = 2.5f)
        p(circle(18f, 44f, 4f), Color(0xFFFF3D8B), stroke = false, alpha = 0.8f)
        p(circle(56f, 44f, 4f), Color(0xFFFF3D8B), stroke = false, alpha = 0.8f)
        p("M31 51q6 5 12 0")
    }.build()
}

/** Snappy melayang naik-turun + balon kata (sama dengan peta versi web). Ketuk untuk tips berikutnya. */
@Composable
fun SnappyBubble(message: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobT",
    )
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.clickable(interactionSource = interaction, indication = null, onClick = onTap),
        verticalAlignment = Alignment.Bottom,
    ) {
        Image(
            SnappyVector,
            contentDescription = "Snappy",
            modifier = Modifier
                .size(66.dp, 75.dp)
                .graphicsLayer { translationY = -6.dp.toPx() * bob; rotationZ = -3f * bob },
        )
        Spacer(Modifier.width(4.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(bottom = 40.dp, end = 4.dp)
                .widthIn(max = 190.dp)
                .doodle(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp), shadow = 3.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
