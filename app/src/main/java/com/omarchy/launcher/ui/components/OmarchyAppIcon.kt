package com.omarchy.launcher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.data.CornerStyle
import com.omarchy.launcher.data.IconStyle
import com.omarchy.launcher.theme.LocalOmarchyPalette

private val GrayscaleColorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun OmarchyAppIcon(
    label: String,
    bitmap: ImageBitmap?,
    iconStyle: IconStyle,
    cornerStyle: CornerStyle,
    hasUnread: Boolean,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmarchyPalette.current
    val shape = RoundedCornerShape(cornerStyle.radius)
    val borderColor = if (hasUnread) palette.accent else palette.muted.copy(alpha = 0.65f)

    when (iconStyle) {
        IconStyle.TERMINAL -> {
            val glyph = remember(label) {
                label.trim().take(2).lowercase().ifEmpty { ">>" }
            }
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(if (hasUnread) palette.selection else palette.lighterBackground)
                    .border(1.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = glyph,
                    color = if (hasUnread) palette.accent else palette.brightForeground,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        IconStyle.TINTED -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(palette.lighterBackground)
                    .border(1.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        colorFilter = GrayscaleColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .clip(RoundedCornerShape((cornerStyle.radius - 1.dp).coerceAtLeast(0.dp)))
                    )
                    // Subtle theme color wash for unified Omarchy palette feel
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.accent.copy(alpha = 0.16f))
                    )
                } else {
                    Text(
                        text = label.take(1).uppercase(),
                        color = palette.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        IconStyle.ORIGINAL -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(palette.darkBackground)
                    .border(1.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
                            .clip(RoundedCornerShape((cornerStyle.radius - 1.dp).coerceAtLeast(0.dp)))
                    )
                } else {
                    Text(
                        text = label.take(1).uppercase(),
                        color = palette.foreground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
