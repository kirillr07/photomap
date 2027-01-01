# Photo Map

![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![MapLibre](https://img.shields.io/badge/MapLibre%20Native-13.8-396CB2)

Локальное Android-приложение для визуализации фотографий из галереи на интерактивной карте по GPS-метаданным EXIF. Индексация, парсинг координат и кэширование выполняются полностью на устройстве без отправки фотографий и метаданных на сервер.

## Скриншоты

| Карта и кластеры | Просмотр фото | Выбор фото |
| :---: | :---: | :---: |
| <img src="docs/screenshots/map.jpg" alt="Map" height="420" /> | <img src="docs/screenshots/preview.jpg" alt="Preview" height="420" /> | <img src="docs/screenshots/choice.jpg" alt="Photo Selection" height="420" /> |

## Возможности

- **Полностью локальная индексация галереи:** чтение через `MediaStore` и `ExifInterface` (`ContentResolver.openInputStream`, с поддержкой `MediaStore.setRequireOriginal` на Android 10+), валидация координат и fallback дат съёмки.
- **Кластеризация с круговыми диаграммами (Donut Charts):**
    - нативная кластеризация в `GeoJsonSource` (MapLibre Supercluster) без Composable-маркеров поверх карты;
    - цветные секторы кольца кластера отражают пропорцию фотографий по годам, в центре — общее количество снимков;
    - одиночные точки раскрашены по году съёмки через GPU-выражение `Expression.match`.
- **Просмотр фотографий (`ModalBottomSheet` + Coil 3):**
    - одиночный снимок: ленивое превью с ограничением декодирования (`1200 px`), дата/время съёмки, GPS-координаты и кнопка «Открыть в галерее»;
    - несколько фото в одной координате или неразделимый кластер: 3-колоночная сетка миниатюр (`300×300 px`) с переходом к просмотру отдельного кадра.
- **Выбор ограниченного набора фотографий (`PhotoSelectionSheet`):**
    - после выдачи доступа ко всей галерее можно в любой момент выбрать конкретные снимки для отображения на карте прямо внутри приложения (3-колоночная сетка только фото с GPS, миниатюры `300×300 px` через Coil 3 и метки года в цветах палитры);
    - применение выборки мгновенно перестраивает кластеры, одиночные точки и гистограмму на `Dispatchers.Default` без повторного чтения EXIF и плавно наводит камеру на выбранные кадры;
    - фильтр действует в рамках текущей сессии и сбрасывается к показу всех фото при повторном запуске приложения (или кнопкой «Сбросить» в верхнем баннере).
- **Гистограмма времени на Compose `Canvas`:**
    - автоматически показывает распределение **по годам** (если фото за 2+ года) или **по 12 месяцам** (если все фото с GPS сделаны в одном году);
    - использует единую с картой палитру `YearColorPalette` и служит цветовой легендой;
    - поддерживает сворачивание и просмотр точного числа фото по тапу на столбец.
- **Мгновенный холодный старт через Room + KSP:** результаты парсинга EXIF кэшируются в SQLite по `id`, `dateModified` и статусу права `ACCESS_MEDIA_LOCATION`; при повторном запуске перепарсиваются только новые или изменённые файлы, а удалённые/отозванные автоматически очищаются.
- **Поддержка матрицы разрешений Android 7–14+ (API 24–34+):** включая частичный доступ к галерее на Android 14+ (`READ_MEDIA_VISUAL_USER_SELECTED`) с возможностью довыбрать фотографии без перезапуска приложения.

## Технологический стек

| Слой | Технологии |
| :--- | :--- |
| **Язык и асинхронность** | Kotlin, Coroutines, `Flow` / `StateFlow`, `ViewModel` |
| **UI** | Jetpack Compose (Material 3), кастомный Compose `Canvas`, Edge-to-Edge |
| **Карта** | MapLibre Native Android SDK (`13.8.0`) |
| **Метаданные и превью** | `androidx.exifinterface` (`1.4.2`), Coil 3 (`3.3.0`) |
| **Локальный кэш** | Room (`2.7.2`) + KSP (`2.3.3`) |
| **Сборка и оптимизация** | Gradle Version Catalog (`libs.versions.toml`), AGP `9.5.3`, R8 (`keepRules`) |

## Быстрый старт

### Требования
- **Android Studio** с поддержкой **AGP 9.5.x** (актуальная сборка на Linux / Windows / macOS).
- **Android SDK** (`minSdk = 24`).
- URL стиля карты в формате MapLibre JSON (например, демо-стиль MapLibre или собственный тайл-провайдер).

### Настройка `local.properties`
URL стиля и ключи тайл-провайдера не хранятся в Git. Добавьте в корневой файл `local.properties` (рядом с `sdk.dir`) строку:

```properties
photomap.mapStyleUrl=https://demotiles.maplibre.org/style.json
```

> При отсутствии ключа `photomap.mapStyleUrl` проект всё равно соберётся, а приложение покажет понятный статус-баннер поверх экрана.

### Сборка и запуск

**Linux / macOS:**
```bash
# Прогон всех JVM unit-тестов
./gradlew testDebugUnitTest

# Сборка debug и release (с R8)
./gradlew assembleDebug assembleRelease

# Установка release-APK на подключённое устройство
adb install -r app/build/outputs/apk/release/app-release.apk
```

**Windows (PowerShell / CMD):**
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
```

> Для локального тестирования оптимизированной `release`-сборки в `app/build.gradle.kts` подключена подпись debug-ключом (`signingConfig = signingConfigs.getByName("debug")`). Перед публикацией в магазин замените её на собственный keystore (не добавляя ключи в Git).

## Структура проекта

```text
app/src/main/
├── keepRules/
│   └── rules.keep                  # Правила сохранения классов для R8 (AGP 9)
└── java/com/example/photomap/
    ├── data/
    │   ├── db/                     # PhotoMapDatabase, PhotoCacheDao, PhotoCacheEntity (Room)
    │   ├── exif/                   # PhotoIndexer, ExifParsers, PhotoCacheReconciler
    │   ├── map/                    # PhotoGeoJsonMapper (GeoJSON + color_slot)
    │   ├── model/                  # PhotoItem (лёгкая модель без Bitmap)
    │   └── timeline/               # YearColorPalette, HistogramAggregator
    ├── ui/
    │   ├── map/                    # MapScreen, PhotoMapView, PhotoMapLayers,
    │   │                           # ClusterDonutSpec, ClusterDonutRenderer
    │   ├── permissions/            # PhotoPermissions (API 24–34+)
    │   ├── sheet/                  # PhotoBottomSheet, PhotoSelectionSheet, PhotoSheetUtils (Coil 3)
    │   ├── state/                  # MapViewModel, MapUiState
    │   ├── timeline/               # PhotoHistogramCard (Compose Canvas)
    │   └── theme/                  # Тема и типографика Material 3
    └── MainActivity.kt
```

## Тестирование

Бизнес-логика вынесена в чистый Kotlin без привязки к Android Context и покрыта быстрыми JVM unit-тестами (`app/src/test/`):

- `ExifParsersTest` — валидация GPS-координат, парсинг EXIF-дат с часовыми поясами и fallback.
- `PhotoCacheReconcilerTest` — попадания в кэш, инвалидация при изменении `dateModified`, смене `ACCESS_MEDIA_LOCATION` и удалении фото.
- `PhotoGeoJsonMapperTest` — порядок `[lon, lat]`, фильтрация фото без GPS и свойства `Feature`.
- `YearColorPaletteTest` — детерминированность слотов и цветов палитры по годам.
- `HistogramAggregatorTest` — группировка по годам и автоматическое переключение на 12 месяцев.
- `ClusterDonutSpecTest` — парсинг квантованных ключей кластеров и нормализация дуг до `360°`.
- `PhotoSheetUtilsTest` — форматирование даты съёмки и координат.

## Архитектура и приватность

- **Без `Bitmap` в состоянии UI:** в RAM хранится только индекс метаданных `PhotoItem`; превью декодируются лениво через Coil 3, а компактные спрайты круговых диаграмм кластеров генерируются строго внутри рендерера `MapView` с LRU-ограничением (`ClusterDonutImageCache`, до 200 иконок).
- **Все тяжёлые операции вне Main-потока:** `MediaStore`, EXIF и Room выполняются на `Dispatchers.IO`, а сборка GeoJSON и агрегация гистограммы — на `Dispatchers.Default`.
- **Локальная обработка:** сетевые запросы используются только MapLibre для загрузки тайлов и стиля карты.

Подробная техническая спецификация и архитектурные решения описаны в [`ARCHITECTURE.md`](ARCHITECTURE.md).