package com.dayboxed.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateElevated
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextSecondary
import com.dayboxed.app.ui.theme.UnfilledStar
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact read-only Letterboxd-style star display (supports 0.5 to 5.0 in 0.5 steps).
 */
@Composable
fun StarRatingDisplay(
    rating: Float,
    modifier: Modifier = Modifier,
    starSize: Dp = 15.dp,
    spacing: Dp = 2.dp,
    showZeroLabel: Boolean = true
) {
    if (rating <= 0f && showZeroLabel) {
        Text(
            text = "— ★",
            color = TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = modifier
        )
        return
    }

    val fullStars = rating.toInt()
    val hasHalf = (rating - fullStars) >= 0.5f

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 1..5) {
            val fillFraction = when {
                i <= fullStars -> 1f
                i == fullStars + 1 && hasHalf -> 0.5f
                else -> 0f
            }
            if (fillFraction > 0f) {
                Canvas(modifier = Modifier.size(starSize)) {
                    drawStarShape(fillFraction = fillFraction, activeColor = LetterboxdGreen, inactiveColor = Color.Transparent)
                }
            }
        }
    }
}

/**
 * Interactive 0.5 - 5.0 (0.5 step) star picker supporting tap and horizontal drag.
 * [minRating] defaults to 0.5f (0-star removed).
 */
@Composable
fun InteractiveStarRatingPicker(
    rating: Float,
    onRatingChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    starSize: Dp = 38.dp,
    starSpacing: Dp = 6.dp,
    minRating: Float = 0.5f
) {
    val density = LocalDensity.current
    val totalWidthDp = (starSize * 5) + (starSpacing * 4)
    val totalWidthPx = with(density) { totalWidthDp.toPx() }
    val currentRating by rememberUpdatedState(rating)
    val currentOnRatingChange by rememberUpdatedState(onRatingChange)
    val haptics = rememberHapticsManager()
    val animatedRating by animateFloatAsState(
        targetValue = rating,
        animationSpec = spring(stiffness = 850f, dampingRatio = 0.9f),
        label = "Star rating fill"
    )

    fun positionToHalfStar(x: Float): Float {
        if (x <= 0f) return minRating
        val ratio = (x / totalWidthPx).coerceIn(0f, 1f)
        val rawHalfSteps = ceil(ratio * 10f).toInt().coerceIn(1, 10)
        return rawHalfSteps / 2f
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 5 interactive half-star canvas strip
        Canvas(
            modifier = Modifier
                .width(totalWidthDp)
                .height(starSize)
                .pointerInput(totalWidthPx) {
                    detectTapGestures { offset ->
                        val picked = positionToHalfStar(offset.x)
                        if (picked != currentRating) {
                            haptics.tick()
                            currentOnRatingChange(picked)
                        }
                    }
                }
                .pointerInput(totalWidthPx) {
                    var lastEmittedRating = currentRating
                    detectHorizontalDragGestures(
                        onDragStart = { lastEmittedRating = currentRating }
                    ) { change, _ ->
                            change.consume()
                            val picked = positionToHalfStar(change.position.x)
                            if (picked != lastEmittedRating) {
                                lastEmittedRating = picked
                                haptics.tick()
                                currentOnRatingChange(picked)
                            }
                        }
                }
        ) {
            val starPx = starSize.toPx()
            val gapPx = starSpacing.toPx()

            for (index in 0 until 5) {
                val left = index * (starPx + gapPx)
                val starNumber = index + 1
                val fill = when {
                    animatedRating >= starNumber -> 1f
                    animatedRating >= starNumber - 0.5f -> 0.5f
                    else -> 0f
                }
                drawStarAt(
                    center = Offset(left + starPx / 2f, starPx / 2f),
                    outerRadius = starPx / 2f,
                    fillFraction = fill,
                    activeColor = LetterboxdGreen,
                    inactiveColor = UnfilledStar
                )
            }
        }
    }
}

private fun DrawScope.drawStarShape(
    fillFraction: Float,
    activeColor: Color,
    inactiveColor: Color
) {
    drawStarAt(
        center = Offset(size.width / 2f, size.height / 2f),
        outerRadius = minOf(size.width, size.height) / 2f,
        fillFraction = fillFraction,
        activeColor = activeColor,
        inactiveColor = inactiveColor
    )
}

private fun DrawScope.drawStarAt(
    center: Offset,
    outerRadius: Float,
    fillFraction: Float,
    activeColor: Color,
    inactiveColor: Color
) {
    val path = createStarPath(center, outerRadius, outerRadius * 0.42f)

    if (inactiveColor != Color.Transparent) {
        drawPath(path = path, color = inactiveColor)
    }

    when {
        fillFraction >= 1f -> drawPath(path = path, color = activeColor)
        fillFraction >= 0.5f -> {
            clipRect(
                left = center.x - outerRadius,
                top = center.y - outerRadius,
                right = center.x,
                bottom = center.y + outerRadius
            ) {
                drawPath(path = path, color = activeColor)
            }
        }
    }
}

private fun createStarPath(center: Offset, outerRadius: Float, innerRadius: Float): Path {
    val path = Path()
    val angleStep = PI / 5.0
    var currentAngle = -PI / 2.0

    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (radius * cos(currentAngle)).toFloat()
        val y = center.y + (radius * sin(currentAngle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        currentAngle += angleStep
    }
    path.close()
    return path
}
