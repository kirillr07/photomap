// ViewModel и состояние UI для индексации галереи (на этапе 3 сюда добавится состояние карты)
package com.example.photomap.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.photomap.data.exif.PhotoIndexer
import com.example.photomap.data.model.PhotoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MapUiState(
    val photos: List<PhotoItem> = emptyList(),
    val isIndexing: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val hasIndexedOnce: Boolean = false,
    val errorMessage: String? = null,
) {
    val withLocationCount: Int
        get() = photos.count { it.hasLocation }

    val withoutLocationCount: Int
        get() = photos.size - withLocationCount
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
                    _uiState.update {
                        it.copy(
                            photos = progress.items,
                            processedCount = progress.processedCount,
                            totalCount = progress.totalCount,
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
