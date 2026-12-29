// Material 3 ModalBottomSheet для просмотра одиночного фото или сетки снимков в одной точке через Coil
package com.example.photomap.ui.sheet

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.photomap.data.model.PhotoItem

private const val PREVIEW_MAX_SIZE_PX = 1200
private const val GRID_THUMB_SIZE_PX = 300

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoBottomSheet(
    photos: List<PhotoItem>,
    onDismiss: () -> Unit,
    onOpenInGallery: (Uri) -> Unit,
) {
    if (photos.isEmpty()) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Сбрасываем выбранное фото внутри группы при выборе другой точки, но сохраняем при повороте экрана
    val groupKey = remember(photos) { photos.map { it.id } }
    var inspectedPhotoId by rememberSaveable(groupKey) { mutableStateOf<Long?>(null) }

    val activePhoto = remember(photos, inspectedPhotoId) {
        if (photos.size == 1) {
            photos.first()
        } else {
            photos.firstOrNull { it.id == inspectedPhotoId }
        }
    }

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
            if (activePhoto != null) {
                SinglePhotoSheetContent(
                    photo = activePhoto,
                    groupSize = photos.size,
                    onBackToGrid = if (photos.size > 1) {
                        { inspectedPhotoId = null }
                    } else {
                        null
                    },
                    onOpenInGallery = { onOpenInGallery(activePhoto.uri) },
                )
            } else {
                PhotoGridSheetContent(
                    photos = photos,
                    onPhotoClick = { photo -> inspectedPhotoId = photo.id },
                )
            }
        }
    }
}

@Composable
private fun SinglePhotoSheetContent(
    photo: PhotoItem,
    groupSize: Int,
    onBackToGrid: (() -> Unit)?,
    onOpenInGallery: () -> Unit,
) {
    val context = LocalContext.current
    var isLoading by remember(photo.id) { mutableStateOf(true) }
    var hasError by remember(photo.id) { mutableStateOf(false) }
    val imageRequest = remember(context, photo.uri) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(PREVIEW_MAX_SIZE_PX)
            .crossfade(true)
            .build()
    }

    if (onBackToGrid != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBackToGrid) {
                Text("← Все фото в точке ($groupSize)")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp, max = 360.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (!hasError) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "Превью фотографии",
                contentScale = ContentScale.Fit,
                onLoading = { isLoading = true },
                onSuccess = { isLoading = false },
                onError = {
                    isLoading = false
                    hasError = true
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (isLoading && !hasError) {
            CircularProgressIndicator()
        }

        if (hasError) {
            Text(
                text = "Не удалось загрузить превью.\nВозможно, файл был удалён или недоступен.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = PhotoSheetUtils.formatPhotoDateTime(photo.timestamp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = PhotoSheetUtils.formatCoordinates(photo.lat, photo.lon),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Button(
        onClick = onOpenInGallery,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Открыть в галерее")
    }
}

@Composable
private fun PhotoGridSheetContent(
    photos: List<PhotoItem>,
    onPhotoClick: (PhotoItem) -> Unit,
) {
    Text(
        text = "Фотографии в этой точке (${photos.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(photos, key = { it.id }) { photo ->
            PhotoGridThumbnail(
                photo = photo,
                onClick = { onPhotoClick(photo) },
            )
        }
    }
}

@Composable
private fun PhotoGridThumbnail(
    photo: PhotoItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var hasError by remember(photo.id) { mutableStateOf(false) }

    val thumbRequest = remember(context, photo.uri) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .size(GRID_THUMB_SIZE_PX, GRID_THUMB_SIZE_PX)
            .crossfade(true)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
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
                modifier = Modifier.padding(4.dp),
            )
        }
    }
}