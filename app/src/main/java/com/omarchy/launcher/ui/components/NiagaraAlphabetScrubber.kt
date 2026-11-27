package com.omarchy.launcher.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.data.CornerStyle
import com.omarchy.launcher.data.ScrubberSide
import com.omarchy.launcher.theme.LocalOmarchyPalette
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Niagara-style thumb wave alphabet scrubber with Omarchy HUD preview box.
 * Index 0 is '★' (Favorites Home), followed by available app sections (A..Z, #).
 */
@Composable
fun NiagaraAlphabetScrubber(
    sections: List<Char>,
    side: ScrubberSide,
    cornerStyle: CornerStyle,
    activeSection: Char?,
    onSelectSection: (Char) -> Unit,
    onSelectFavorites: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmarchyPalette.current
    val haptics = LocalHapticFeedback.current
    val items = remember(sections) { listOf('★') + sections }

    var railHeightPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var pointerY by remember { mutableFloatStateOf(0f) }
    var lastSelectedIndex by remember { mutableIntStateOf(-1) }

    fun triggerAtY(y: Float) {
        if (items.isEmpty() || railHeightPx <= 0f) return
        val clampedY = y.coerceIn(0f, railHeightPx - 1f)
        pointerY = clampedY
        val idx = ((clampedY / railHeightPx) * items.size).toInt().coerceIn(0, items.lastIndex)
        if (idx != lastSelectedIndex) {
            lastSelectedIndex = idx
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val char = items[idx]
            if (char == '★') {
                onSelectFavorites()
            } else {
                onSelectSection(char)
            }
        }
    }

    val bubbleChar = if (isDragging && lastSelectedIndex in items.indices) {
        items[lastSelectedIndex]
    } else null

    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = if (side == ScrubberSide.RIGHT) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        // Floating Omarchy HUD letter preview while scrubbing
        AnimatedVisibility(
            visible = bubbleChar != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (side == ScrubberSide.RIGHT) Alignment.TopEnd else Alignment.TopStart)
                .offset {
                    val xOffset = if (side == ScrubberSide.RIGHT) -220 else 220
                    val yOffset = (pointerY - 72f).roundToInt().coerceAtLeast(0)
                    IntOffset(xOffset, yOffset)
                }
        ) {
            val shape = RoundedCornerShape(cornerStyle.radius)
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(shape)
                    .background(palette.darkerBackground.copy(alpha = 0.94f))
                    .border(1.5.dp, palette.accent, shape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = bubbleChar?.toString().orEmpty(),
                    color = palette.accent,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Scrubber rail
        Column(
            modifier = Modifier
                .width(42.dp)
                .fillMaxHeight()
                .padding(vertical = 8.dp)
                .onSizeChanged { railHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(items) {
                    detectTapGestures { offset ->
                        isDragging = true
                        triggerAtY(offset.y)
                        isDragging = false
                    }
                }
                .pointerInput(items) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            lastSelectedIndex = -1
                            triggerAtY(offset.y)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            triggerAtY(change.position.y)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEachIndexed { idx, ch ->
                val itemCenterY = ((idx + 0.5f) / items.size) * railHeightPx
                val distNorm = if (isDragging) {
                    kotlin.math.abs(pointerY - itemCenterY) / (railHeightPx / items.size * 2.8f)
                } else 10f

                val wave = if (isDragging) exp(-distNorm * distNorm * 0.9f) else 0f
                val direction = if (side == ScrubberSide.RIGHT) -1f else 1f
                val tx = wave * 56f * direction
                val scale = 1f + wave * 0.5f
                val isActive = (isDragging && lastSelectedIndex == idx) || (!isDragging && activeSection == ch)

                Text(
                    text = ch.toString(),
                    color = when {
                        isActive -> palette.accent
                        wave > 0.25f -> palette.brightForeground
                        ch == '★' -> palette.yellow
                        else -> palette.darkForeground
                    },
                    fontSize = 11.sp,
                    fontWeight = if (isActive || wave > 0.35f) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.graphicsLayer {
                        translationX = tx
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }
        }
    }
}
