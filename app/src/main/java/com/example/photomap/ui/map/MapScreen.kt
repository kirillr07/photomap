// Главный экран приложения: permission-gate, полноэкранная карта MapLibre, оверлеи статуса и Bottom Sheet
package com.example.photomap.ui.map

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photomap.BuildConfig
import com.example.photomap.ui.permissions.PhotoPermissionState
import com.example.photomap.ui.permissions.PhotoPermissions
import com.example.photomap.ui.sheet.PhotoBottomSheet
import com.example.photomap.ui.sheet.PhotoSelectionSheet
import com.example.photomap.ui.sheet.PhotoSheetUtils
import com.example.photomap.ui.state.MapViewModel
import com.example.photomap.ui.timeline.PhotoHistogramCard

@Composable
fun MapScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var permissionState by remember { mutableStateOf(PhotoPermissions.checkState(context)) }
    var styleLoadError by remember { mutableStateOf<String?>(null) }
    var isSelectionSheetOpen by rememberSaveable { mutableStateOf(false) }

    val viewModel: MapViewModel = viewModel(
        factory = remember(context) { MapViewModel.factory(context) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val updated = PhotoPermissions.checkState(context)
        permissionState = updated
        if (updated.canReadPhotos) {
            viewModel.startIndexing(updated.hasMediaLocation)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val updated = PhotoPermissions.checkState(context)
        val locationJustGranted = !permissionState.hasMediaLocation && updated.hasMediaLocation
        permissionState = updated
        if (updated.canReadPhotos && locationJustGranted) {
            viewModel.startIndexing(updated.hasMediaLocation)
        }
    }

    LaunchedEffect(permissionState.canReadPhotos, permissionState.hasMediaLocation) {
        if (permissionState.canReadPhotos && !uiState.hasIndexedOnce && !uiState.isIndexing) {
            viewModel.startIndexing(permissionState.hasMediaLocation)
        }
    }

    if (!permissionState.canReadPhotos) {
        PermissionGateScreen(
            onRequestPermissions = {
                permissionsLauncher.launch(PhotoPermissions.requiredPermissions())
            },
            onOpenSettings = { PhotoPermissions.openAppSettings(context) },
            modifier = modifier,
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        PhotoMapView(
            styleUrl = BuildConfig.MAP_STYLE_URL,
            featureCollection = uiState.featureCollection,
            availableYears = uiState.availableYears,
            photos = uiState.displayedPhotos,
            isIndexing = uiState.isIndexing,
            cameraState = uiState.cameraState,
            hasInitializedCamera = uiState.hasInitializedCamera,
            cameraFocusVersion = uiState.cameraFocusVersion,
            onCameraIdle = viewModel::onCameraIdle,
            onCameraInitialized = viewModel::onCameraInitialized,
            onUserMovedCamera = viewModel::onUserMovedCamera,
            onPhotosSelected = viewModel::onPhotosSelected,
            onEmptyMapTapped = viewModel::onDismissSelection,
            onStyleLoadFailed = { msg -> styleLoadError = msg },
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (BuildConfig.MAP_STYLE_URL.isBlank()) {
                StatusBanner(
                    title = "Не задан URL стиля карты",
                    subtitle = "Добавьте photomap.mapStyleUrl в local.properties и пересоберите проект.",
                )
            }

            styleLoadError?.let { error ->
                StatusBanner(
                    title = "Не удалось загрузить стиль карты",
                    subtitle = error,
                )
            }

            if (uiState.isIndexing) {
                IndexingProgressBanner(
                    processed = uiState.processedCount,
                    total = uiState.totalCount,
                )
            }

            PermissionOverlayBanner(
                permissionState = permissionState,
                onRequestMore = {
                    permissionsLauncher.launch(PhotoPermissions.requiredPermissions())
                },
            )

            uiState.errorMessage?.let { error ->
                StatusBanner(
                    title = "Ошибка индексации",
                    subtitle = error,
                )
            }

            if (uiState.hasIndexedOnce && !uiState.isIndexing && uiState.withLocationCount == 0) {
                StatusBanner(
                    title = "Фотографии с GPS не найдены",
                    subtitle = "Всего проиндексировано: ${uiState.photos.size}. Добавьте снимки с геолокацией или проверьте доступ к EXIF.",
                )
            }

            if (uiState.withLocationCount > 0) {
                if (uiState.isFilterActive) {
                    ActiveFilterBanner(
                        selectedCount = uiState.displayedWithLocationCount,
                        totalCount = uiState.withLocationCount,
                        onEdit = {
                            viewModel.onDismissSelection()
                            isSelectionSheetOpen = true
                        },
                        onReset = viewModel::clearPhotoFilter,
                    )
                } else {
                    FilledTonalButton(
                        onClick = {
                            viewModel.onDismissSelection()
                            isSelectionSheetOpen = true
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Выбрать фото")
                    }
                }
            }
        }

        if (uiState.histogram.buckets.isNotEmpty()) {
            PhotoHistogramCard(
                histogram = uiState.histogram,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }

    if (uiState.selectedPhotos.isNotEmpty()) {
        PhotoBottomSheet(
            photos = uiState.selectedPhotos,
            onDismiss = viewModel::onDismissSelection,
            onOpenInGallery = { uri ->
                val opened = PhotoSheetUtils.openInGallery(context, uri)
                if (!opened) {
                    Toast.makeText(
                        context,
                        "Не найдено приложение для просмотра фото",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    if (isSelectionSheetOpen && uiState.withLocationCount > 0) {
        val selectablePhotos = remember(uiState.photos) {
            uiState.photos
                .filter { it.hasLocation }
                .sortedByDescending { it.timestamp }
        }
        PhotoSelectionSheet(
            photos = selectablePhotos,
            initialSelectedIds = uiState.filterPhotoIds,
            onApplySelection = { selectedIds ->
                viewModel.applyPhotoFilter(selectedIds)
                isSelectionSheetOpen = false
            },
            onShowAll = {
                viewModel.clearPhotoFilter()
                isSelectionSheetOpen = false
            },
            onDismiss = { isSelectionSheetOpen = false },
        )
    }
}

@Composable
private fun PermissionGateScreen(
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = "Photo Map",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Чтобы показать ваши фотографии на карте, приложению нужен доступ к галерее и GPS-метаданным EXIF. Данные обрабатываются локально на устройстве.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Разрешить доступ к фото")
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Открыть настройки приложения")
            }
        }
    }
}

@Composable
private fun IndexingProgressBanner(
    processed: Int,
    total: Int,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Индексация фото: $processed / $total",
                style = MaterialTheme.typography.labelLarge,
            )
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { processed.toFloat() / total },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PermissionOverlayBanner(
    permissionState: PhotoPermissionState,
    onRequestMore: () -> Unit,
) {
    val (title, actionLabel) = when {
        permissionState.isPartialAccess ->
            "Частичный доступ: видны только выбранные фото" to "Довыбрать"
        !permissionState.hasMediaLocation ->
            "Нет доступа к GPS в EXIF — координаты скрыты системой" to "Разрешить"
        else -> return
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            TextButton(onClick = onRequestMore) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun StatusBanner(
    title: String,
    subtitle: String,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActiveFilterBanner(
    selectedCount: Int,
    totalCount: Int,
    onEdit: () -> Unit,
    onReset: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Показано: $selectedCount из $totalCount",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onEdit) {
                Text("Изменить")
            }
            TextButton(onClick = onReset) {
                Text("Сбросить")
            }
        }
    }
}