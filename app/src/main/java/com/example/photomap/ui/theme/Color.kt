// Цветовая палитра Material 3 для UI-элементов приложения Photo Map
package com.example.photomap.ui.theme

import androidx.compose.ui.graphics.Color

// Нейтральные тёмные поверхности (без розового/коричневого оттенка)
val DarkBackground = Color(0xFF121316)
val DarkSurface = Color(0xFF181A1F)
val DarkSurfaceLow = Color(0xFF1E2026)      // фон ElevatedCard (гистограмма, баннеры)
val DarkSurfaceContainer = Color(0xFF23262E) // фон ModalBottomSheet
val DarkSurfaceHigh = Color(0xFF2B2F38)
val DarkSurfaceHighest = Color(0xFF343944)   // заглушки миниатюр

val DarkOnSurface = Color(0xFFECEDF0)
val DarkOnSurfaceVariant = Color(0xFFA2A8B4)
val DarkOutline = Color(0xFF454B57)

// Акцентный цвет для тёмной темы (можно заменить на любой пресет из таблицы ниже)
val DarkPrimary = Color(0xFF7CC4FA)             // «Свернуть», «Изменить», рамка выбора, Button
val DarkOnPrimary = Color(0xFF0A2233)           // текст на Button и галочка ✓
val DarkPrimaryContainer = Color(0xFF1B3B54)
val DarkOnPrimaryContainer = Color(0xFFD6EEFF)

// Кнопка «Выбрать фото» (FilledTonalButton использует secondaryContainer)
val DarkSecondaryContainer = Color(0xFF283442)
val DarkOnSecondaryContainer = Color(0xFFE3EEF8)

// Светлая тема (если на устройстве включена светлая системная тема)
val LightPrimary = Color(0xFF1D6FA5)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD8E8F6)
val LightOnSecondaryContainer = Color(0xFF132D42)
