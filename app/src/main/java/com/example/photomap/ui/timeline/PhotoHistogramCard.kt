// Обзорная гистограмма распределения фотографий по годам/месяцам на Compose Canvas (цветовая легенда к карте)
package com.example.photomap.ui.timeline

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.photomap.data.timeline.HistogramBucket
import com.example.photomap.data.timeline.HistogramData
import kotlin.math.max

@Composable
fun PhotoHistogramCard(
    histogram: HistogramData,
    modifier: Modifier = Modifier,
) {
    if (histogram.buckets.isEmpty()) return

    val bucketsSignature = remember(histogram.buckets) {
        histogram.buckets.map { it.key }
    }
    var isExpanded by rememberSaveable { mutableStateOf(true) }
    var selectedBucketKey by rememberSaveable(bucketsSignature) { mutableStateOf<String?>(null) }

    val selectedBucket = remember(histogram.buckets, selectedBucketKey) {
        selectedBucketKey?.let { key -> histogram.buckets.firstOrNull { it.key == key } }
    }

    val headerText = remember(histogram, selectedBucket) {
        if (selectedBucket != null) {
            "${selectedBucket.fullLabel}: ${selectedBucket.count} фото"
        } else if (histogram.isMonthly && histogram.singleYear != null) {
            "${histogram.singleYear} по месяцам • ${histogram.totalGeotaggedWithDate} фото"
        } else {
            "По годам • ${histogram.totalGeotaggedWithDate} фото"
        }
    }

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selectedBucket != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(selectedBucket.colorArgb)),
                        )
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }

                TextButton(onClick = { isExpanded = !isExpanded }) {
                    Text(if (isExpanded) "Свернуть" else "График")
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                HistogramCanvas(
                    buckets = histogram.buckets,
                    maxCount = histogram.maxCount,
                    selectedBucketKey = selectedBucketKey,
                    onBucketTap = { bucket ->
                        selectedBucketKey = if (selectedBucketKey == bucket.key) null else bucket.key
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .padding(bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun HistogramCanvas(
    buckets: List<HistogramBucket>,
    maxCount: Int,
    selectedBucketKey: String?,
    onBucketTap: (HistogramBucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val defaultLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectedLabelColor = MaterialTheme.colorScheme.onSurface

    // Предварительно измеряем подписи вне фазы отрисовки, чтобы Canvas не делал лишних аллокаций
    val measuredLabels = remember(buckets, labelStyle, textMeasurer) {
        buckets.map { bucket ->
            textMeasurer.measure(text = bucket.label, style = labelStyle)
        }
    }

    Canvas(
        modifier = modifier.pointerInput(buckets) {
            detectTapGestures { tapOffset ->
                if (buckets.isEmpty() || size.width == 0) return@detectTapGestures
                val index = ((tapOffset.x / size.width.toFloat()) * buckets.size)
                    .toInt()
                    .coerceIn(0, buckets.lastIndex)
                onBucketTap(buckets[index])
            }
        },
    ) {
        if (buckets.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas

        val topPaddingPx = 6.dp.toPx()
        val labelAreaHeightPx = 20.dp.toPx()
        val baselineY = (size.height - labelAreaHeightPx).coerceAtLeast(topPaddingPx + 1f)
        val chartHeight = (baselineY - topPaddingPx).coerceAtLeast(1f)
        val minBarHeightPx = 4.dp.toPx()
        val cornerRadiusPx = 4.dp.toPx()
        val minLabelGapPx = 6.dp.toPx()

        // Базовая горизонтальная ось
        drawLine(
            color = axisColor,
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.dp.toPx(),
        )

        val slotWidth = size.width / buckets.size
        val barWidth = (slotWidth * 0.68f).coerceIn(4.dp.toPx(), 32.dp.toPx())
        var lastLabelRightEdge = Float.NEGATIVE_INFINITY

        buckets.forEachIndexed { index, bucket ->
            val centerX = slotWidth * index + slotWidth / 2f
            val isSelected = selectedBucketKey == bucket.key
            val hasAnySelection = selectedBucketKey != null

            if (bucket.count > 0 && maxCount > 0) {
                val rawHeight = (bucket.count.toFloat() / maxCount.toFloat()) * chartHeight
                val barHeight = max(rawHeight, minBarHeightPx).coerceAtMost(chartHeight)
                val barAlpha = if (!hasAnySelection || isSelected) 1f else 0.35f
                val barColor = Color(bucket.colorArgb).copy(alpha = barAlpha)

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x = centerX - barWidth / 2f, y = baselineY - barHeight),
                    size = Size(width = barWidth, height = barHeight),
                    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                )
            } else {
                // В месячном режиме отмечаем пустые месяцы едва заметной риской на оси
                drawLine(
                    color = axisColor.copy(alpha = 0.7f),
                    start = Offset(centerX - barWidth * 0.25f, baselineY - 1.dp.toPx()),
                    end = Offset(centerX + barWidth * 0.25f, baselineY - 1.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
            }

            // Подпись оси X с автоматическим прореживанием, чтобы текст никогда не налезал друг на друга
            val textLayout = measuredLabels[index]
            val textLeft = (centerX - textLayout.size.width / 2f)
                .coerceIn(0f, (size.width - textLayout.size.width).coerceAtLeast(0f))

            if (textLeft >= lastLabelRightEdge + minLabelGapPx) {
                drawText(
                    textLayoutResult = textLayout,
                    color = if (isSelected) selectedLabelColor else defaultLabelColor,
                    topLeft = Offset(x = textLeft, y = baselineY + 4.dp.toPx()),
                )
                lastLabelRightEdge = textLeft + textLayout.size.width
            }
        }
    }
}
