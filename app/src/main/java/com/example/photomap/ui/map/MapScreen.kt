// Главный экран приложения: permission-gate, полноэкранная карта MapLibre и оверлеи статуса
package com.example.photomap.ui.map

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photomap.BuildConfig
import com.example.photomap.data.model.PhotoItem
import com.example.photomap.ui.permissions.PhotoPermissionState
import com.example.photomap.ui.permissions.PhotoPermissions
import com.example.photomap.ui.state.MapViewModel
import java.util.Locale

@Composable
fun MapScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var permissionState by remember { mutableStateOf(PhotoPermissions.checkState(context)) }
    var styleLoadError by remember { mutableStateOf<String?>(null) }

    val viewModel: MapViewModel = viewModel(
        factory = remember(context) { MapViewModel.factory(context) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val updated = PhotoPermissions.checkState(context)
        permissionState = updated
        // После довыбора фото на Android 14+ или выдачи прав сразу переиндексируем галерею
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

    // Первый автозапуск индексации при старте с уже выданными правами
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
            photos = uiState.photos,
            isIndexing = uiState.isIndexing,
            cameraState = uiState.cameraState,
            hasInitializedCamera = uiState.hasInitializedCamera,
            onCameraIdle = viewModel::onCameraIdle,
            onCameraInitialized = viewModel::onCameraInitialized,
            onUserMovedCamera = viewModel::onUserMovedCamera,
            onPhotoTapped = viewModel::onPhotoTapped,
            onEmptyMapTapped = viewModel::onDismissSelection,
            onStyleLoadFailed = { msg -> styleLoadError = msg },
            modifier = Modifier.fillMaxSize(),
        )

        // Верхние статус-оверлеи с учётом системного статус-бара (edge-to-edge)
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
        }

        // Временная нижняя карточка при клике по точке (на этапе 4 станет Bottom Sheet с превью через Coil)
        uiState.selectedPhoto?.let { photo ->
            SelectedPhotoBanner(
                photo = photo,
                onDismiss = viewModel::onDismissSelection,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            )
        }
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
private fun SelectedPhotoBanner(
    photo: PhotoItem,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coordsText = if (photo.lat != null && photo.lon != null) {
        String.format(Locale.US, "%.5f, %.5f", photo.lat, photo.lon)
    } else {
        "—"
    }

    ElevatedCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Фото #${photo.id}  •  ${if (photo.year > 0) photo.year else "год неизвестен"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = coordsText,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    }
}