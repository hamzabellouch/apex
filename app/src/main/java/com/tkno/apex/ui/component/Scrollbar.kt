package com.tkno.apex.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A sleek, capsule-shaped scrollbar indicator for LazyColumn.
 * Tracks list scrolling smoothly from top to bottom and supports fast drag-to-scroll.
 */
@Composable
fun LazyColumnScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    thumbColor: Color = Color(0xFF48AFFF),
    trackColor: Color = Color.Transparent,
    thumbWidth: Dp = 4.dp,
    minThumbHeight: Dp = 40.dp,
    maxThumbHeight: Dp = 120.dp,
    thumbShape: Shape = CircleShape,
    autoHide: Boolean = true,
) {
    val totalItems = listState.layoutInfo.totalItemsCount
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val canScroll = listState.canScrollForward || listState.canScrollBackward

    if (totalItems <= 1 || visibleItems.isEmpty() || !canScroll) {
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    // Real-time scroll progress derived from LazyListState
    val listScrollProgress by remember(listState) {
        derivedStateOf {
            if (!listState.canScrollBackward) {
                0f
            } else if (!listState.canScrollForward) {
                1f
            } else {
                val firstIndex = listState.firstVisibleItemIndex
                val firstOffset = listState.firstVisibleItemScrollOffset
                val firstItemSize = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
                val offsetFraction = if (firstItemSize > 0) firstOffset.toFloat() / firstItemSize.toFloat() else 0f
                val maxIndex = (listState.layoutInfo.totalItemsCount - listState.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1)
                ((firstIndex + offsetFraction) / maxIndex).coerceIn(0f, 1f)
            }
        }
    }

    val activeProgress = if (isDragging) dragProgress else listScrollProgress

    // Auto-hide animation: visible during scrolling / dragging, fades out after 1.2s idle
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress, isDragging) {
        if (listState.isScrollInProgress || isDragging) {
            isVisible = true
        } else {
            delay(1200L)
            isVisible = false
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (!autoHide || isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (isVisible) 150 else 500),
        label = "scrollbar_alpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .alpha(alpha)
            .width(thumbWidth + 14.dp) // Touch target area
    ) {
        val availableHeight = maxHeight
        val availableHeightPx = with(density) { availableHeight.toPx() }
        val minThumbPx = with(density) { minThumbHeight.toPx() }
        val maxThumbPx = with(density) { maxThumbHeight.toPx() }

        val visibleRatio = (visibleItems.size.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
        val thumbHeightPx = (availableHeightPx * visibleRatio).coerceIn(minThumbPx, maxThumbPx)
        val thumbHeight = with(density) { thumbHeightPx.toDp() }

        val trackTravelDistancePx = (availableHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val travelDistance = availableHeight - thumbHeight
        val thumbOffsetY = travelDistance * activeProgress

        // Drag-to-scroll gesture detector on the scrollbar track
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(thumbWidth + 14.dp)
                .pointerInput(totalItems, trackTravelDistancePx) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val touchY = offset.y.coerceIn(0f, availableHeightPx)
                            val targetProgress = (touchY / availableHeightPx).coerceIn(0f, 1f)
                            dragProgress = targetProgress
                            val targetItemIndex = (targetProgress * (totalItems - 1)).toInt().coerceIn(0, totalItems - 1)
                            coroutineScope.launch {
                                listState.scrollToItem(targetItemIndex)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val newProgress = (dragProgress + dragAmount / trackTravelDistancePx).coerceIn(0f, 1f)
                            dragProgress = newProgress
                            val targetItemIndex = (newProgress * (totalItems - 1)).toInt().coerceIn(0, totalItems - 1)
                            coroutineScope.launch {
                                listState.scrollToItem(targetItemIndex)
                            }
                        }
                    )
                }
        ) {
            // Background capsule track
            if (trackColor != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(thumbWidth)
                        .background(trackColor, thumbShape)
                )
            }

            // Foreground moving capsule thumb
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = thumbOffsetY)
                    .size(width = thumbWidth, height = thumbHeight)
                    .background(thumbColor, thumbShape)
            )
        }
    }
}
