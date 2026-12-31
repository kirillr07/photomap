# Photo Map

![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![MapLibre](https://img.shields.io/badge/MapLibre%20Native-13.8-396CB2)

A local-first Android app for visualizing photos from your gallery on an interactive map using EXIF GPS metadata. Indexing, coordinate parsing, and caching run entirely on the device — no photos or metadata are ever uploaded to a server.

## Screenshots

| Map & Clusters | Photo Preview | Photo Selection |
| :---: | :---: | :---: |
| <img src="docs/screenshots/map.jpg" alt="Map" height="420" /> | <img src="docs/screenshots/preview.jpg" alt="Preview" height="420" /> | <img src="docs/screenshots/choice.jpg" alt="Photo Selection" height="420" /> |

## Features

- **Fully local gallery indexing:** reads photos via `MediaStore` and `ExifInterface` (`ContentResolver.openInputStream`, with `MediaStore.setRequireOriginal` support on Android 10+), validates GPS coordinates, and falls back across capture date fields.
- **Clustering with Donut Charts:**
    - native clustering in `GeoJsonSource` (MapLibre Supercluster) without Composable markers overlaid on the map;
    - colored ring sectors represent the proportion of photos per year, with the total count shown in the center;
    - unclustered points are colored by capture year via a GPU `Expression.match` expression.
- **Photo preview (`ModalBottomSheet` + Coil 3):**
    - single photo: lazy preview with capped decoding (`1200 px`), capture date/time, GPS coordinates, and an "Open in gallery" button;
    - multiple photos at the same coordinates or an unsplit cluster: 3-column thumbnail grid (`300×300 px`) with drill-down into an individual frame.
- **In-app photo subset selection (`PhotoSelectionSheet`):**
    - after granting full gallery access, you can pick specific photos to display on the map right inside the app (3-column grid of geotagged photos only, `300×300 px` Coil 3 thumbnails, and year badges matching the map palette);
    - applying a selection immediately rebuilds clusters, unclustered points, and the histogram on `Dispatchers.Default` without re-reading EXIF, and smoothly animates the camera to fit the selected photos;
    - the filter lasts for the current session and resets to the full gallery on app restart (or via the "Reset" button in the top banner).
- **Timeline histogram on Compose `Canvas`:**
    - automatically displays distribution **by year** (when photos span 2+ years) or **by 12 months** (when all geotagged photos were taken in a single year);
    - shares `YearColorPalette` with the map and doubles as a color legend;
    - supports collapsing/expanding and tapping a bar to view the exact photo count.
- **Instant cold start with Room + KSP:** EXIF parsing results are cached in SQLite keyed by `id`, `dateModified`, and `ACCESS_MEDIA_LOCATION` permission state; subsequent launches only re-parse new or modified files, while deleted or revoked entries are automatically pruned.
- **Android 7–14+ (API 24–34+) permission matrix support:** including Android 14+ partial gallery access (`READ_MEDIA_VISUAL_USER_SELECTED`) with an in-app prompt to select additional photos without restarting.

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language & async** | Kotlin, Coroutines, `Flow` / `StateFlow`, `ViewModel` |
| **UI** | Jetpack Compose (Material 3), custom Compose `Canvas`, Edge-to-Edge |
| **Map** | MapLibre Native Android SDK (`13.8.0`) |
| **Metadata & thumbnails** | `androidx.exifinterface` (`1.4.2`), Coil 3 (`3.3.0`) |
| **Local cache** | Room (`2.7.2`) + KSP (`2.3.3`) |
| **Build & optimization** | Gradle Version Catalog (`libs.versions.toml`), AGP `9.5.3`, R8 (`keepRules`) |

## Quick Start

### Requirements
- **Android Studio** with **AGP 9.5.x** support (current release on Linux / Windows / macOS).
- **Android SDK** (`minSdk = 24`).
- A MapLibre JSON map style URL (e.g., the MapLibre demo style or your own tile provider).

### Configuring `local.properties`
The style URL and tile provider keys are not stored in Git. Add the following line to your root `local.properties` file (next to `sdk.dir`):

```properties
photomap.mapStyleUrl=https://demotiles.maplibre.org/style.json
```

> If `photomap.mapStyleUrl` is missing, the project will still build and the app will display a clear status banner overlay at the top of the screen.

### Build & Run

**Linux / macOS:**
```bash
# Run all JVM unit tests
./gradlew testDebugUnitTest

# Build debug and release APKs (with R8)
./gradlew assembleDebug assembleRelease

# Install the release APK on a connected device
adb install -r app/build/outputs/apk/release/app-release.apk
```

**Windows (PowerShell / CMD):**
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
```

> For local testing of the optimized `release` build, `app/build.gradle.kts` signs it with the debug key (`signingConfig = signingConfigs.getByName("debug")`). Replace this with your own keystore before publishing to a store (and never commit keys to Git).

## Project Structure

```text
app/src/main/
├── keepRules/
│   └── rules.keep                  # R8 keep rules (AGP 9)
└── java/com/example/photomap/
    ├── data/
    │   ├── db/                     # PhotoMapDatabase, PhotoCacheDao, PhotoCacheEntity (Room)
    │   ├── exif/                   # PhotoIndexer, ExifParsers, PhotoCacheReconciler
    │   ├── map/                    # PhotoGeoJsonMapper (GeoJSON + color_slot)
    │   ├── model/                  # PhotoItem (lightweight model without Bitmap)
    │   └── timeline/               # YearColorPalette, HistogramAggregator
    ├── ui/
    │   ├── map/                    # MapScreen, PhotoMapView, PhotoMapLayers,
    │   │                           # ClusterDonutSpec, ClusterDonutRenderer
    │   ├── permissions/            # PhotoPermissions (API 24–34+)
    │   ├── sheet/                  # PhotoBottomSheet, PhotoSelectionSheet, PhotoSheetUtils (Coil 3)
    │   ├── state/                  # MapViewModel, MapUiState
    │   ├── timeline/               # PhotoHistogramCard (Compose Canvas)
    │   └── theme/                  # Material 3 theme and typography
    └── MainActivity.kt
```

## Testing

Business logic is extracted into pure Kotlin with no Android `Context` dependencies and covered by fast JVM unit tests (`app/src/test/`):

- `ExifParsersTest` — GPS coordinate validation, EXIF date parsing with timezone offsets, and fallbacks.
- `PhotoCacheReconcilerTest` — cache hits, invalidation on `dateModified` changes, `ACCESS_MEDIA_LOCATION` toggles, and deleted photos.
- `PhotoGeoJsonMapperTest` — `[lon, lat]` coordinate ordering, filtering out photos without GPS, and `Feature` properties.
- `YearColorPaletteTest` — deterministic year-to-slot and color mapping.
- `HistogramAggregatorTest` — grouping by year and automatic fallback to 12 months.
- `ClusterDonutSpecTest` — quantized cluster icon key parsing and arc normalization to `360°`.
- `PhotoSheetUtilsTest` — capture date and coordinate formatting.

## Architecture & Privacy

- **No `Bitmap` in UI state:** RAM holds only the `PhotoItem` metadata index; previews are decoded lazily via Coil 3, and compact cluster donut sprites are generated strictly inside the `MapView` renderer with an LRU cap (`ClusterDonutImageCache`, up to 120 icons).
- **Heavy work off the Main thread:** `MediaStore`, EXIF, and Room operations run on `Dispatchers.IO`, while GeoJSON construction and histogram aggregation run on `Dispatchers.Default`.
- **Local processing:** network requests are used solely by MapLibre to fetch map tiles and styles.

For the full technical specification and architectural decisions, see [`ARCHITECTURE.md`](ARCHITECTURE.md) (in Russian).
