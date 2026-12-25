package com.example.photomap.ui.permissions

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.photomap.BuildConfig
import com.example.photomap.ui.theme.PhotomapTheme

/**
 * Временный экран диагностики runtime-разрешений и конфигурации `BuildConfig.MAP_STYLE_URL`.
 */
@Composable
fun PermissionStatusScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    var permissionState by remember {
        mutableStateOf(PhotoPermissions.checkState(context))
    }

    // Обновляем статус прав при возврате из системного диалога или настроек приложения
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permissionState = PhotoPermissions.checkState(context)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionState = PhotoPermissions.checkState(context)
    }

    PermissionStatusContent(
        state = permissionState,
        mapStyleUrl = BuildConfig.MAP_STYLE_URL,
        sdkInt = Build.VERSION.SDK_INT,
        androidRelease = Build.VERSION.RELEASE,
        onRequestPermissions = {
            permissionsLauncher.launch(PhotoPermissions.requiredPermissions())
        },
        onOpenSettings = {
            PhotoPermissions.openAppSettings(context)
        },
        modifier = modifier
    )
}

@Composable
private fun PermissionStatusContent(
    state: PhotoPermissionState,
    mapStyleUrl: String,
    sdkInt: Int,
    androidRelease: String,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Photo Map — диагностика",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Android $androidRelease (API $sdkInt)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AccessSummaryCard(state = state)

            PermissionDetailsCard(statuses = state.permissionStatuses)

            ActionButtons(
                state = state,
                onRequestPermissions = onRequestPermissions,
                onOpenSettings = onOpenSettings
            )

            MapConfigCard(mapStyleUrl = mapStyleUrl)
        }
    }
}

@Composable
private fun AccessSummaryCard(state: PhotoPermissionState) {
    val (accessTitle, isPositive) = when (state.accessLevel) {
        PhotoAccessLevel.FULL -> "Полный доступ к галерее" to true
        PhotoAccessLevel.PARTIAL -> "Частичный доступ (выбранные фото)" to true
        PhotoAccessLevel.DENIED -> "Доступ к фото запрещён" to false
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Сводка доступа",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            StatusRow(
                label = "Фотографии",
                value = accessTitle,
                isGranted = isPositive
            )

            StatusRow(
                label = "GPS в EXIF (Media Location)",
                value = if (state.hasMediaLocation) "Доступен" else "Не выдан",
                isGranted = state.hasMediaLocation
            )

            if (state.isPartialAccess) {
                Text(
                    text = "В режиме частичного доступа приложение видит только выбранные снимки. Вы можете довыбрать фото или разрешить доступ ко всей галерее.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (state.canReadPhotos && !state.hasMediaLocation) {
                Text(
                    text = "Без ACCESS_MEDIA_LOCATION Android скрывает GPS-теги при чтении фото из MediaStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PermissionDetailsCard(statuses: List<PermissionStatusItem>) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Runtime-разрешения для текущего API",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            statuses.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.permission.removePrefix("android.permission."),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    StatusBadge(
                        text = if (item.isGranted) "Выдано" else "Нет",
                        isPositive = item.isGranted
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionButtons(
    state: PhotoPermissionState,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val primaryLabel = when {
        !state.canReadPhotos -> "Запросить разрешения"
        state.isPartialAccess -> "Довыбрать фото / Расширить доступ"
        !state.hasMediaLocation -> "Запросить доступ к геолокации"
        else -> "Проверить разрешения повторно"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onRequestPermissions,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = primaryLabel)
        }

        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Открыть настройки приложения")
        }
    }
}

@Composable
private fun MapConfigCard(mapStyleUrl: String) {
    val isConfigured = mapStyleUrl.isNotBlank()
    val displayHost = remember(mapStyleUrl) {
        Uri.parse(mapStyleUrl).host?.takeIf { it.isNotBlank() } ?: "задан"
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BuildConfig.MAP_STYLE_URL",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                StatusBadge(
                    text = if (isConfigured) "Задан" else "Пусто",
                    isPositive = isConfigured
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = if (isConfigured) {
                    "Хост: $displayHost"
                } else {
                    "Не задан. Добавьте photomap.mapStyleUrl=<URL> в local.properties."
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (isConfigured) FontFamily.Monospace else FontFamily.Default,
                color = if (isConfigured) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    value: String,
    isGranted: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
        StatusBadge(
            text = if (isGranted) "ОК" else "Нет",
            isPositive = isGranted
        )
    }
}

@Composable
private fun StatusBadge(
    text: String,
    isPositive: Boolean
) {
    val containerColor = if (isPositive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isPositive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PermissionStatusPreview() {
    PhotomapTheme {
        PermissionStatusContent(
            state = PhotoPermissionState(
                accessLevel = PhotoAccessLevel.PARTIAL,
                hasMediaLocation = true,
                permissionStatuses = listOf(
                    PermissionStatusItem("android.permission.READ_MEDIA_IMAGES", false),
                    PermissionStatusItem("android.permission.READ_MEDIA_VISUAL_USER_SELECTED", true),
                    PermissionStatusItem("android.permission.ACCESS_MEDIA_LOCATION", true)
                )
            ),
            mapStyleUrl = "https://demotiles.maplibre.org/style.json",
            sdkInt = 34,
            androidRelease = "14",
            onRequestPermissions = {},
            onOpenSettings = {}
        )
    }
}
