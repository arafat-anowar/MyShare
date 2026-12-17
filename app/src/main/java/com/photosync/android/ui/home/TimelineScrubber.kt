package com.photosync.android.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

data class TimelineAnchor(
    val yearMonth: YearMonth,
    val label: String,
    val firstItemIndex: Int,
    val itemCount: Int,
)

object TimelineIndex {
    private val labelFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())

    /**
     * Maps date-grouped grid sections into month/year anchors matching LazyVerticalGrid item indices
     * (1 sticky header item + `group.items.size` grid items per DateGroup).
     */
    fun buildMonthAnchors(dateGroups: List<DateGroup>): List<TimelineAnchor> {
        if (dateGroups.isEmpty()) return emptyList()
        val anchors = mutableListOf<TimelineAnchor>()
        var runningIndex = 0
        var activeMonth: YearMonth? = null
        var activeStartIndex = 0
        var activeCount = 0

        dateGroups.forEach { group ->
            val ym = YearMonth.from(group.date)
            val prevMonth = activeMonth
            if (prevMonth == null) {
                activeMonth = ym
                activeStartIndex = runningIndex
                activeCount = group.items.size
            } else if (prevMonth != ym) {
                anchors += TimelineAnchor(
                    yearMonth = prevMonth,
                    label = prevMonth.format(labelFormatter),
                    firstItemIndex = activeStartIndex,
                    itemCount = activeCount,
                )
                activeMonth = ym
                activeStartIndex = runningIndex
                activeCount = group.items.size
            } else {
                activeCount += group.items.size
            }
            runningIndex += 1 + group.items.size
        }

        activeMonth?.let { lastMonth ->
            anchors += TimelineAnchor(
                yearMonth = lastMonth,
                label = lastMonth.format(labelFormatter),
                firstItemIndex = activeStartIndex,
                itemCount = activeCount,
            )
        }
        return anchors
    }

    fun anchorForFraction(
        anchors: List<TimelineAnchor>,
        fraction: Float,
    ): TimelineAnchor? {
        if (anchors.isEmpty()) return null
        val clamped = fraction.coerceIn(0f, 1f)
        val idx = (clamped * (anchors.size - 1)).roundToInt().coerceIn(0, anchors.lastIndex)
        return anchors[idx]
    }

    fun anchorForVisibleItem(
        anchors: List<TimelineAnchor>,
        firstVisibleItemIndex: Int,
    ): TimelineAnchor? {
        if (anchors.isEmpty()) return null
        return anchors.lastOrNull { it.firstItemIndex <= firstVisibleItemIndex } ?: anchors.first()
    }
}

private class ScrubberTrackMetrics(var usableHeightPx: Float = 1f)

/**
 * Right-edge draggable month/year fast-scrubber overlay using Layout-phase offset deferral
 * so scrolling never forces grid recomposition.
 */
@Composable
fun TimelineFastScrubber(
    anchors: List<TimelineAnchor>,
    firstVisibleItemIndexProvider: () -> Int,
    totalGridItems: Int,
    onJumpToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (anchors.size < 2 || totalGridItems <= 0) return

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val trackMetrics = remember { ScrubberTrackMetrics() }

    val handleSizeDp = 38.dp
    val density = LocalDensity.current
    val handleSizePx = with(density) { handleSizeDp.toPx() }
    val bubbleGapPx = with(density) { 42.dp.roundToPx() }
    val safeTotalItems = totalGridItems.coerceAtLeast(1).toFloat()

    fun currentOffsetY(): Int {
        val fraction = if (isDragging) {
            dragFraction
        } else {
            (firstVisibleItemIndexProvider().toFloat() / safeTotalItems).coerceIn(0f, 1f)
        }
        return (fraction * trackMetrics.usableHeightPx).roundToInt()
    }

    val dragAnchor = if (isDragging) {
        TimelineIndex.anchorForFraction(anchors, dragFraction)
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(176.dp)
            .padding(top = 12.dp, bottom = 104.dp, end = 6.dp)
            .onSizeChanged { size ->
                trackMetrics.usableHeightPx = (size.height.toFloat() - handleSizePx).coerceAtLeast(1f)
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(36.dp)
                .pointerInput(anchors) {
                    detectTapGestures { offset ->
                        val nextFraction = ((offset.y - handleSizePx / 2f) / trackMetrics.usableHeightPx)
                            .coerceIn(0f, 1f)
                        TimelineIndex.anchorForFraction(anchors, nextFraction)?.let { target ->
                            onJumpToIndex(target.firstItemIndex)
                        }
                    }
                }
                .pointerInput(anchors) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val nextFraction = ((offset.y - handleSizePx / 2f) / trackMetrics.usableHeightPx)
                                .coerceIn(0f, 1f)
                            dragFraction = nextFraction
                            TimelineIndex.anchorForFraction(anchors, nextFraction)?.let { target ->
                                onJumpToIndex(target.firstItemIndex)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, _ ->
                            change.consume()
                            val nextFraction = ((change.position.y - handleSizePx / 2f) / trackMetrics.usableHeightPx)
                                .coerceIn(0f, 1f)
                            dragFraction = nextFraction
                            TimelineIndex.anchorForFraction(anchors, nextFraction)?.let { target ->
                                onJumpToIndex(target.firstItemIndex)
                            }
                        },
                    )
                },
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDragging) 0.98f else 0.85f),
                shadowElevation = if (isDragging) 8.dp else 3.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, currentOffsetY()) }
                    .size(width = 28.dp, height = handleSizeDp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.UnfoldMore,
                        contentDescription = "Scroll timeline by month",
                        tint = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isDragging && dragAnchor != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-bubbleGapPx, currentOffsetY()) },
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.height(36.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = dragAnchor?.label.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                }
            }
        }
    }
}
