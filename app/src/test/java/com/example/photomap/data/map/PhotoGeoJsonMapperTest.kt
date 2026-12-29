// Unit-тесты конвертации фотографий в GeoJSON FeatureCollection (порядок lon/lat, фильтрация, свойства)
package com.example.photomap.data.map

import com.example.photomap.data.timeline.YearColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.geojson.Point

class PhotoGeoJsonMapperTest {

    @Test
    fun toFeature_mapsLonLatOrderAndPropertiesCorrectly() {
        val feature = PhotoGeoJsonMapper.toFeature(
            id = 42L,
            lat = 54.3520,
            lon = 18.6466,
            year = 2025,
            timestamp = 1_750_000_000_000L,
        )!!

        val point = feature.geometry() as Point
        assertEquals(18.6466, point.longitude(), 1e-6)
        assertEquals(54.3520, point.latitude(), 1e-6)
        assertEquals(42L, feature.getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID).toLong())
        assertEquals(2025, feature.getNumberProperty(PhotoGeoJsonMapper.PROP_YEAR).toInt())
        assertEquals(
            1_750_000_000_000L,
            feature.getNumberProperty(PhotoGeoJsonMapper.PROP_TIMESTAMP).toLong(),
        )
        assertEquals(
            YearColorPalette.colorSlotForYear(2025),
            feature.getNumberProperty(PhotoGeoJsonMapper.PROP_COLOR_SLOT).toInt(),
        )
    }

    @Test
    fun toFeature_returnsNullForMissingOrInvalidCoordinates() {
        assertNull(PhotoGeoJsonMapper.toFeature(1L, null, 18.6, 2025, 100L))
        assertNull(PhotoGeoJsonMapper.toFeature(2L, 54.3, null, 2025, 100L))
        assertNull(PhotoGeoJsonMapper.toFeature(3L, 0.0, 0.0, 2025, 100L))
        assertNull(PhotoGeoJsonMapper.toFeature(4L, 95.0, 18.6, 2025, 100L))
    }

    @Test
    fun toFeatureCollectionFromPoints_filtersOutPhotosWithoutValidLocation() {
        val points = listOf(
            PhotoGeoJsonMapper.GeoPhotoPoint(1L, 54.3520, 18.6466, 2024, 1_700_000_000_000L),
            PhotoGeoJsonMapper.GeoPhotoPoint(2L, null, null, 2024, 1_700_000_001_000L),
            PhotoGeoJsonMapper.GeoPhotoPoint(3L, 0.0, 0.0, 2025, 1_710_000_000_000L),
            PhotoGeoJsonMapper.GeoPhotoPoint(4L, 52.2297, 21.0122, 2025, 1_720_000_000_000L),
        )

        val collection = PhotoGeoJsonMapper.toFeatureCollectionFromPoints(points)
        val features = collection.features().orEmpty()

        assertEquals(2, features.size)
        assertEquals(1L, features[0].getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID).toLong())
        assertEquals(4L, features[1].getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID).toLong())
    }
}
