package com.example.photomap.ui.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Уровень доступа приложения к фотографиям устройства.
 */
enum class PhotoAccessLevel {
    /** Полный доступ ко всей галерее. */
    FULL,

    /** Частичный доступ к выбранным пользователем фото (Android 14+, API 34+). */
    PARTIAL,

    /** Доступ к фотографиям не предоставлен. */
    DENIED
}

/**
 * Состояние отдельного runtime-разрешения.
 */
data class PermissionStatusItem(
    val permission: String,
    val isGranted: Boolean
)

/**
 * Сводное состояние разрешений на чтение фотографий и их GPS-метаданных.
 */
data class PhotoPermissionState(
    val accessLevel: PhotoAccessLevel,
    val hasMediaLocation: Boolean,
    val permissionStatuses: List<PermissionStatusItem>
) {
    val canReadPhotos: Boolean
        get() = accessLevel != PhotoAccessLevel.DENIED

    val isPartialAccess: Boolean
        get() = accessLevel == PhotoAccessLevel.PARTIAL
}

/**
 * Матрица и проверка runtime-разрешений для работы с фотографиями на API 24–34+.
 */
object PhotoPermissions {

    /**
     * Возвращает список runtime-разрешений, актуальных для указанной версии Android SDK.
     */
    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> = when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        )

        sdkInt == Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        )

        sdkInt >= Build.VERSION_CODES.Q -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        )

        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }

    /**
     * Проверяет текущее состояние разрешений в системе.
     */
    fun checkState(context: Context): PhotoPermissionState {
        return evaluateState(
            isGranted = { permission ->
                ContextCompat.checkSelfPermission(context, permission) ==
                    PackageManager.PERMISSION_GRANTED
            },
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    /**
     * Вычисляет [PhotoPermissionState] по предикату проверки прав и уровню SDK.
     */
    fun evaluateState(
        isGranted: (String) -> Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): PhotoPermissionState {
        val required = requiredPermissions(sdkInt)
        val statuses = required.map { permission ->
            PermissionStatusItem(
                permission = permission,
                isGranted = isGranted(permission)
            )
        }

        val accessLevel = when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> when {
                isGranted(Manifest.permission.READ_MEDIA_IMAGES) -> PhotoAccessLevel.FULL
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccessLevel.PARTIAL
                else -> PhotoAccessLevel.DENIED
            }

            sdkInt == Build.VERSION_CODES.TIRAMISU -> {
                if (isGranted(Manifest.permission.READ_MEDIA_IMAGES)) {
                    PhotoAccessLevel.FULL
                } else {
                    PhotoAccessLevel.DENIED
                }
            }

            else -> {
                if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    PhotoAccessLevel.FULL
                } else {
                    PhotoAccessLevel.DENIED
                }
            }
        }

        val hasMediaLocation = if (sdkInt >= Build.VERSION_CODES.Q) {
            isGranted(Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            accessLevel != PhotoAccessLevel.DENIED
        }

        return PhotoPermissionState(
            accessLevel = accessLevel,
            hasMediaLocation = hasMediaLocation,
            permissionStatuses = statuses
        )
    }

    /**
     * Открывает системный экран настроек приложения для ручной выдачи разрешений.
     */
    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
