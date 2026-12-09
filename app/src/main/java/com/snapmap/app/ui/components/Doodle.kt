package com.snapmap.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.snapmap.app.ui.theme.Ink

/** Warna garis doodle: tinta gelap di mode terang, pink muda di mode gelap agar tetap terlihat. */
@Composable
fun doodleInk(): Color = if (isSystemInDarkTheme()) Color(0xFFFFC2DC) else Ink

/**
 * Gaya stiker kartun (sama dengan web `.ol`): garis tepi tebal + bayangan tegas bergeser ke kanan-bawah.
 * Pasang SEBELUM clip/background agar bayangan tidak terpotong.
 */
fun Modifier.doodle(
    shape: Shape = RoundedCornerShape(22.dp),
    shadow: Dp = 4.dp,
    stroke: Dp = 3.dp,
): Modifier = composed {
    val ink = doodleInk()
    this
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val o = shadow.toPx()
            translate(o, o) { drawOutline(outline, ink) }
        }
        .border(stroke, ink, shape)
}
