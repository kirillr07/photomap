// Unit-тесты сверки кэша Room с актуальной выборкой MediaStore
package com.example.photomap.data.exif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCacheReconcilerTest {

    private data class FakeMediaEntry(
        val id: Long,
        val dateModified: Long,
    )

    @Test
    fun reconcile_returnsFullCacheHitWhenGalleryAndPermissionsUnchanged() {
        val entries = listOf(
            FakeMediaEntry(id = 1L, dateModified = 100L),
            FakeMediaEntry(id = 2L, dateModified = 200L),
        )
        val cached = listOf(
            record(id = 1L, dateModified = 100L, withLocationAccess = true),
            record(id = 2L, dateModified = 200L, withLocationAccess = true),
        )

        val result = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = cached,
            hasMediaLocation = true,
            idOf = { it.id },
            dateModifiedOf = { it.dateModified },
        )

        assertEquals(2, result.cacheHits.size)
        assertTrue(result.toParse.isEmpty())
        assertTrue(result.staleIdsToDelete.isEmpty())
    }

    @Test
    fun reconcile_reparsesPhotoWhenDateModifiedChanges() {
        val entries = listOf(FakeMediaEntry(id = 1L, dateModified = 150L))
        val cached = listOf(record(id = 1L, dateModified = 100L, withLocationAccess = true))

        val result = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = cached,
            hasMediaLocation = true,
            idOf = { it.id },
            dateModifiedOf = { it.dateModified },
        )

        assertTrue(result.cacheHits.isEmpty())
        assertEquals(listOf(FakeMediaEntry(1L, 150L)), result.toParse)
        assertTrue(result.staleIdsToDelete.isEmpty())
    }

    @Test
    fun reconcile_reparsesWhenMediaLocationPermissionChangesInEitherDirection() {
        val entries = listOf(FakeMediaEntry(id = 1L, dateModified = 100L))

        // Пользователь выдал ACCESS_MEDIA_LOCATION позже — нужно перечитать GPS
        val grantedResult = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = listOf(record(id = 1L, dateModified = 100L, withLocationAccess = false)),
            hasMediaLocation = true,
            idOf = { it.id },
            dateModifiedOf = { it.dateModified },
        )
        assertTrue(grantedResult.cacheHits.isEmpty())
        assertEquals(1, grantedResult.toParse.size)

        // Пользователь отозвал ACCESS_MEDIA_LOCATION — старые координаты нельзя оставлять в кэше
        val revokedResult = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = listOf(record(id = 1L, dateModified = 100L, withLocationAccess = true)),
            hasMediaLocation = false,
            idOf = { it.id },
            dateModifiedOf = { it.dateModified },
        )
        assertTrue(revokedResult.cacheHits.isEmpty())
        assertEquals(1, revokedResult.toParse.size)
    }

    @Test
    fun reconcile_handlesMixedHitsNewEditedAndDeletedEntries() {
        val entries = listOf(
            FakeMediaEntry(id = 1L, dateModified = 100L), // не менялось -> hit
            FakeMediaEntry(id = 2L, dateModified = 250L), // изменилось -> toParse
            FakeMediaEntry(id = 3L, dateModified = 300L), // новое -> toParse
        )
        val cached = listOf(
            record(id = 1L, dateModified = 100L, withLocationAccess = true),
            record(id = 2L, dateModified = 200L, withLocationAccess = true),
            record(id = 99L, dateModified = 900L, withLocationAccess = true), // удалено / отозвано -> delete
        )

        val result = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = cached,
            hasMediaLocation = true,
            idOf = { it.id },
            dateModifiedOf = { it.dateModified },
        )

        assertEquals(listOf(1L), result.cacheHits.map { it.id })
        assertEquals(listOf(2L, 3L), result.toParse.map { it.id })
        assertEquals(listOf(99L), result.staleIdsToDelete)
    }

    private fun record(
        id: Long,
        dateModified: Long,
        withLocationAccess: Boolean,
    ) = CachedPhotoRecord(
        id = id,
        dateModified = dateModified,
        timestamp = 1_750_000_000_000L,
        lat = if (withLocationAccess) 54.352 else null,
        lon = if (withLocationAccess) 18.6466 else null,
        year = 2025,
        indexedWithLocationAccess = withLocationAccess,
    )
}
