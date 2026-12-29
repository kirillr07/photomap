// Конвертация индекса фотографий в GeoJSON FeatureCollection с цветовым слотом для кластеров MapLibre
package com.example.photomap.data.map

import com.example.photomap.data.exif.ExifParsers
import com.example.photomap.data.model.PhotoItem
import com.example.photomap.data.timeline.YearColorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

object PhotoGeoJsonMapper {

    const val PROP_PHOTO_ID = "photo_id"
    const val PROP_YEAR = "year"
    const val PROP_TIMESTAMP = "timestamp"
    const val PROP_COLOR_SLOT = "color_slot"

    internal data class GeoPhotoPoint(
        val id: Long,
        val lat: Double?,
        val lon: Double?,
        val year: Int,
        val timestamp: Long,
    )

    /**
     * Асинхронно собирает FeatureCollection на фоновом потоке Dispatchers.Default,
     * чтобы конвертация тысяч снимков не задерживала кадры UI.
     */
    suspend fun buildFeatureCollection(photos: List<PhotoItem>): FeatureCollection =
        withContext(Dispatchers.Default) {
            toFeatureCollection(photos)
        }

    fun toFeatureCollection(photos: List<PhotoItem>): FeatureCollection {
        val features = photos.mapNotNull { photo ->
            toFeature(
                id = photo.id,
                lat = photo.lat,
                lon = photo.lon,
                year = photo.year,
                timestamp = photo.timestamp,
            )
        }
        return FeatureCollection.fromFeatures(features)
    }

    internal fun toFeatureCollectionFromPoints(points: List<GeoPhotoPoint>): FeatureCollection {
        val features = points.mapNotNull { point ->
            toFeature(
                id = point.id,
                lat = point.lat,
                lon = point.lon,
                year = point.year,
                timestamp = point.timestamp,
            )
        }
        return FeatureCollection.fromFeatures(features)
    }

    fun toFeature(
        id: Long,
        lat: Double?,
        lon: Double?,
        year: Int,
        timestamp: Long,
    ): Feature? {
        val (validLat, validLon) = ExifParsers.validateCoordinates(lat, lon) ?: return null
        // В спецификации GeoJSON порядок координат всегда [долгота, широта] (lon, lat)
        val geometry = Point.fromLngLat(validLon, validLat)
        return Feature.fromGeometry(geometry).apply {
            addNumberProperty(PROP_PHOTO_ID, id)
            addNumberProperty(PROP_YEAR, year)
            addNumberProperty(PROP_TIMESTAMP, timestamp)
            addNumberProperty(PROP_COLOR_SLOT, YearColorPalette.colorSlotForYear(year))
        }
    }
}
