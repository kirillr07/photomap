// ViewModel и состояние UI: индексация галереи, GeoJSON-источник, гистограмма и выбор фото на карте
package com.example.photomap.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.photomap.data.db.PhotoMapDatabase
import com.example.photomap.data.exif.PhotoIndexer
import com.example.photomap.data.map.PhotoGeoJsonMapper
import com.example.photomap.data.model.PhotoItem
import com.example.photomap.data.timeline.HistogramAggregator
import com.example.photomap.data.timeline.HistogramData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.geojson.FeatureCollection

data class MapCameraState(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
)

data class MapUiState(
    val photos: List<PhotoItem> = emptyList(),
    val featureCollection: FeatureCollection = FeatureCollection.fromFeatures(emptyList()),
    val histogram: HistogramData = HistogramData.Empty,
    val isIndexing: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val hasIndexedOnce: Boolean = false,
    val errorMessage: String? = null,
    val cameraState: MapCameraState? = null,
    val hasInitializedCamera: Boolean = false,
    val selectedPhotoIds: List<Long> = emptyList(),
    val filterPhotoIds: Set<Long>? = null,
    val cameraFocusVersion: Int = 0,
) {
    val isFilterActive: Boolean
        get() = filterPhotoIds != null

    val displayedPhotos: List<PhotoItem>
        get() {
            val activeFilter = filterPhotoIds ?: return photos
            return photos.filter { it.id in activeFilter }
        }

    val withLocationCount: Int
        get() = photos.count { it.hasLocation }

    val displayedWithLocationCount: Int
        get() = displayedPhotos.count { it.hasLocation }

    val withoutLocationCount: Int
        get() = photos.size - withLocationCount

    val availableYears: List<Int>
        get() = histogram.years

    val selectedPhotos: List<PhotoItem>
        get() {
            if (selectedPhotoIds.isEmpty()) return emptyList()
            val selectedSet = selectedPhotoIds.toHashSet()
            return displayedPhotos
                .filter { it.id in selectedSet }
                .sortedByDescending { it.timestamp }
        }
}

class MapViewModel(
    private val photoIndexer: PhotoIndexer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var indexingJob: Job? = null
    private var filterJob: Job? = null

    fun startIndexing(hasMediaLocation: Boolean) {
        indexingJob?.cancel()
        filterJob?.cancel()
        indexingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isIndexing = true,
                    processedCount = 0,
                    totalCount = 0,
                    errorMessage = null,
                )
            }

            try {
                photoIndexer.indexPhotos(hasMediaLocation).collect { progress ->
                    val visibleItems = filterPhotos(progress.items, _uiState.value.filterPhotoIds)
                    val collection = PhotoGeoJsonMapper.buildFeatureCollection(visibleItems)
                    val histogram = HistogramAggregator.buildHistogram(visibleItems)
                    _uiState.update { state ->
                        val availableIds = visibleItems.asSequence().map { it.id }.toHashSet()
                        val remainingSelected = state.selectedPhotoIds.filter { it in availableIds }
                        state.copy(
                            photos = progress.items,
                            featureCollection = collection,
                            histogram = histogram,
                            processedCount = progress.processedCount,
                            totalCount = progress.totalCount,
                            selectedPhotoIds = remainingSelected,
                        )
                    }
                }
                val currentState = _uiState.value
                if (currentState.filterPhotoIds != null) {
                    val existingIds = currentState.photos.asSequence().map { it.id }.toHashSet()
                    val remainingFilter = currentState.filterPhotoIds.intersect(existingIds)
                    if (remainingFilter.isEmpty()) {
                        val fullCollection = PhotoGeoJsonMapper.buildFeatureCollection(currentState.photos)
                        val fullHistogram = HistogramAggregator.buildHistogram(currentState.photos)
                        _uiState.update {
                            it.copy(
                                filterPhotoIds = null,
                                featureCollection = fullCollection,
                                histogram = fullHistogram,
                            )
                        }
                    } else if (remainingFilter.size != currentState.filterPhotoIds.size) {
                        _uiState.update { it.copy(filterPhotoIds = remainingFilter) }
                    }
                }
                _uiState.update {
                    it.copy(
                        isIndexing = false,
                        hasIndexedOnce = true,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isIndexing = false,
                        errorMessage = e.message ?: "Ошибка индексации галереи",
                    )
                }
            }
        }
    }

    fun onCameraIdle(lat: Double, lon: Double, zoom: Double) {
        _uiState.update {
            it.copy(cameraState = MapCameraState(lat = lat, lon = lon, zoom = zoom))
        }
    }

    fun onCameraInitialized(lat: Double, lon: Double, zoom: Double) {
        _uiState.update {
            it.copy(
                cameraState = MapCameraState(lat = lat, lon = lon, zoom = zoom),
                hasInitializedCamera = true,
            )
        }
    }

    fun onUserMovedCamera() {
        _uiState.update { it.copy(hasInitializedCamera = true) }
    }

    fun onPhotosSelected(photoIds: List<Long>) {
        val uniqueIds = photoIds.distinct()
        if (uniqueIds.isEmpty()) return
        _uiState.update { it.copy(selectedPhotoIds = uniqueIds) }
    }

    fun onDismissSelection() {
        _uiState.update { it.copy(selectedPhotoIds = emptyList()) }
    }

    fun applyPhotoFilter(selectedIds: Set<Long>) {
        if (selectedIds.isEmpty()) {
            clearPhotoFilter()
            return
        }
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val allPhotos = _uiState.value.photos
            val allGeotaggedIds = withContext(Dispatchers.Default) {
                allPhotos.asSequence().filter { it.hasLocation }.map { it.id }.toHashSet()
            }
            val validSelected = selectedIds.intersect(allGeotaggedIds)
            if (validSelected.isEmpty()) return@launch

            // Если отмечены все фото с GPS — возвращаемся в обычный режим без фильтра
            val normalizedFilter = if (validSelected.size == allGeotaggedIds.size) {
                null
            } else {
                validSelected
            }

            val visiblePhotos = filterPhotos(allPhotos, normalizedFilter)
            val collection = PhotoGeoJsonMapper.buildFeatureCollection(visiblePhotos)
            val histogram = HistogramAggregator.buildHistogram(visiblePhotos)

            _uiState.update { state ->
                state.copy(
                    filterPhotoIds = normalizedFilter,
                    featureCollection = collection,
                    histogram = histogram,
                    selectedPhotoIds = emptyList(),
                    cameraFocusVersion = state.cameraFocusVersion + 1,
                )
            }
        }
    }

    fun clearPhotoFilter() {
        if (_uiState.value.filterPhotoIds == null) return
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val allPhotos = _uiState.value.photos
            val collection = PhotoGeoJsonMapper.buildFeatureCollection(allPhotos)
            val histogram = HistogramAggregator.buildHistogram(allPhotos)

            _uiState.update { state ->
                state.copy(
                    filterPhotoIds = null,
                    featureCollection = collection,
                    histogram = histogram,
                    selectedPhotoIds = emptyList(),
                    cameraFocusVersion = state.cameraFocusVersion + 1,
                )
            }
        }
    }

    private suspend fun filterPhotos(
        allPhotos: List<PhotoItem>,
        filterIds: Set<Long>?,
    ): List<PhotoItem> {
        if (filterIds == null) return allPhotos
        return withContext(Dispatchers.Default) {
            allPhotos.filter { it.id in filterIds }
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer {
                    val cacheDao = PhotoMapDatabase.getInstance(appContext).photoCacheDao()
                    MapViewModel(PhotoIndexer(appContext.contentResolver, cacheDao))
                }
            }
        }
    }
}