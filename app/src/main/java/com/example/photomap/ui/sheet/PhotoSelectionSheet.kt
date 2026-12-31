// Material 3 ModalBottomSheet для выбора ограниченного набора фотографий для отображения на карте
package com.example.photomap.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.photomap.data.model.PhotoItem
import com.example.photomap.data.timeline.YearColorPalette

private const val PICKER_THUMB_SIZE_PX = 300

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSelectionSheet(
    photos: List<PhotoItem>,
    initialSelectedIds: Set<Long>?,
    onApplySelection: (Set<Long>) -> Unit,
    onShowAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (photos.isEmpty()) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableIds = remember(photos) { photos.asSequence().map { it.id }.toHashSet() }

    // Храним черновик выбора через LongArray, чтобы он переживал поворот экрана
    val draftSaver = remember {
        Saver<Set<Long>, LongArray>(
            save = { it.toLongArray() },
            restore = { it.toHashSet() },
        )
    }
    var draftSelectedIds by rememberSaveable(stateSaver = draftSaver) {
        mutableStateOf(initialSelectedIds ?: emptySet())
    }

    val effectiveSelected = remember(draftSelectedIds, availableIds) {
        draftSelectedIds.intersect(availableIds)
    }
    val allSelected = effectiveSelected.size == availableIds.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Выбор фото для карты",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Выбрано: ${effectiveSelected.size} из ${photos.size} (только с GPS)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextButton(
                    onClick = {
                        draftSelectedIds = if (allSelected) emptySet() else availableIds
                    },
                ) {
                    Text(if (allSelected) "Снять все" else "Выбрать все")
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(photos, key = { it.id }) { photo ->
                    val isSelected = photo.id in effectiveSelected
                    SelectablePhotoThumbnail(
                        photo = photo,
                        isSelected = isSelected,
                        onToggle = {
                            draftSelectedIds = if (isSelected) {
                                effectiveSelected - photo.id
                            } else {
                                effectiveSelected + photo.id
                            }
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (initialSelectedIds != null) {
                    OutlinedButton(
                        onClick = onShowAll,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Показать все")
                    }
                }
                Button(
                    onClick = { onApplySelection(effectiveSelected) },
                    enabled = effectiveSelected.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Показать (${effectiveSelected.size})")
                }
            }
        }
    }
}

@Composable
private fun SelectablePhotoThumbnail(
    photo: PhotoItem,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    var hasError by remember(photo.id) { mutableStateOf(false) }

    val thumbRequest = remember(context, photo.uri) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(PICKER_THUMB_SIZE_PX, PICKER_THUMB_SIZE_PX)
            .crossfade(true)
            .build()
    }

    val shape = RoundedCornerShape(8.dp)
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.5.dp, color = primaryColor, shape = shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onToggle),
    ) {
        if (!hasError) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = "Миниатюра фотографии",
                contentScale = ContentScale.Crop,
                onError = { hasError = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = "Нет файла",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(4.dp),
            )
        }

        // Индикатор выбора в правом верхнем углу
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (isSelected) primaryColor else Color.Black.copy(alpha = 0.35f))
                .border(width = 1.5.dp, color = Color.White, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                Text(
                    text = "✓",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Компактная метка года внизу слева с цветом из палитры карты
        if (photo.year > 0) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(YearColorPalette.colorArgbForYear(photo.year))),
                )
                Text(
                    text = photo.year.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
