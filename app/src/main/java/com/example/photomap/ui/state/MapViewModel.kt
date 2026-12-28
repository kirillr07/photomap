// ViewModel и состояние UI для индексации галереи, GeoJSON-источника и взаимодействия с картой
package com.example.photomap.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.photomap.data.exif.PhotoIndexer
import com.example.photomap.data.map.PhotoGeoJsonMapper
import com.example.photomap.data.model.PhotoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.geojson.FeatureCollection

data class MapCameraState(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
)

data class MapUiState(
    val photos: List<PhotoItem> = emptyList(),
    val featureCollection: FeatureCollection = FeatureCollection.fromFeatures(emptyList()),
    val isIndexing: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val hasIndexedOnce: Boolean = false,
    val errorMessage: String? = null,
    val cameraState: MapCameraState? = null,
    val hasInitializedCamera: Boolean = false,
    val selectedPhotoId: Long? = null,
) {
    val withLocationCount: Int
        get() = photos.count { it.hasLocation }

    val withoutLocationCount: Int
        get() = photos.size - withLocationCount

    val selectedPhoto: PhotoItem?
        get() = selectedPhotoId?.let { id -> photos.firstOrNull { it.id == id } }
}

class MapViewModel(
    private val photoIndexer: PhotoIndexer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private var indexingJob: Job? = null

    fun startIndexing(hasMediaLocation: Boolean) {
        indexingJob?.cancel()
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
                    val collection = PhotoGeoJsonMapper.buildFeatureCollection(progress.items)
                    _uiState.update { state ->
                        val stillExists = state.selectedPhotoId?.let { id ->
                            progress.items.any { it.id == id }
                        } ?: false
                        state.copy(
                            photos = progress.items,
                            featureCollection = collection,
                            processedCount = progress.processedCount,
                            totalCount = progress.totalCount,
                            selectedPhotoId = if (stillExists) state.selectedPhotoId else null,
                        )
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

    fun onPhotoTapped(photoId: Long) {
        _uiState.update { it.copy(selectedPhotoId = photoId) }
    }

    fun onDismissSelection() {
        _uiState.update { it.copy(selectedPhotoId = null) }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer {
                    MapViewModel(PhotoIndexer(appContext.contentResolver))
                }
            }
        }
    }
}