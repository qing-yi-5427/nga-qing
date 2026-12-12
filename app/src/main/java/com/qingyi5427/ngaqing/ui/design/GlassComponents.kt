package com.qingyi5427.ngaqing.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The rail and editor use the same high-contrast surface without a backdrop layer. */
@Composable
fun NgaGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    shadowElevation: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val tint = surface.copy(alpha = 0.97f)
    val dark = surface.luminance() < 0.5f
    val rim = if (dark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    }
    val base = modifier.shadow(shadowElevation, shape, clip = false).clip(shape)
    CompositionLocalProvider(LocalContentColor provides onSurface) {
        Box(
            modifier = base.glassFill(tint, rim, shape, dark),
            content = content
        )
    }
}

private fun Modifier.glassFill(color: Color, rim: Color, shape: Shape, dark: Boolean): Modifier =
    this.then(
        Modifier
            .background(color, shape)
            .border(BorderStroke(1.dp, rim), shape)
            .drawWithContent {
                drawContent()
                val highlight = Color.White.copy(alpha = if (dark) 0.20f else 0.86f)
                drawLine(
                    highlight,
                    start = Offset(18.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
    )
