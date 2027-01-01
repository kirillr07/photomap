// Unit-тесты разбора ID спрайта круговой диаграммы кластера и нормализации углов дуг
package com.example.photomap.ui.map

import com.example.photomap.data.timeline.YearColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterDonutSpecTest {

    @Test
    fun parseSlices_returnsNullForForeignOrMalformedIconIds() {
        assertFalse(ClusterDonutSpec.isDonutIconId("road-shield"))
        assertNull(ClusterDonutSpec.parseSlices("road-shield"))
        assertNull(ClusterDonutSpec.parseSlices(""))
        assertNull(ClusterDonutSpec.parseSlices("cluster-donut:1-2-3"))
        val invalidTokenParts = MutableList(YearColorPalette.TOTAL_SLOTS) { "0" }.apply {
            this[4] = "abc"
        }
        assertNull(
            ClusterDonutSpec.parseSlices(
                ClusterDonutSpec.ICON_PREFIX + invalidTokenParts.joinToString("-"),
            ),
        )
        val negativeParts = MutableList(YearColorPalette.TOTAL_SLOTS) { "0" }.apply {
            this[4] = "-1"
        }
        assertNull(
            ClusterDonutSpec.parseSlices(
                ClusterDonutSpec.ICON_PREFIX + negativeParts.joinToString("-"),
            ),
        )
    }

    @Test
    fun parseSlices_handlesSingleColorCluster() {
        val weights = IntArray(YearColorPalette.TOTAL_SLOTS)
        weights[4] = 10
        val iconId = ClusterDonutSpec.buildIconId(weights)

        assertTrue(ClusterDonutSpec.isDonutIconId(iconId))
        val slices = ClusterDonutSpec.parseSlices(iconId)!!

        assertEquals(1, slices.size)
        assertEquals(4, slices[0].slot)
        assertEquals(YearColorPalette.colorArgbForSlot(4), slices[0].colorArgb)
        assertEquals(360f, slices[0].sweepAngle, 1e-4f)
    }

    @Test
    fun parseSlices_splitsMixedClusterProportionallyAndSumsTo360() {
        // 3 цвета в пропорции 1 : 1 : 2 -> 90°, 90°, 180°
        val weights = IntArray(YearColorPalette.TOTAL_SLOTS)
        weights[0] = 2
        weights[3] = 2
        weights[5] = 4

        val slices = ClusterDonutSpec.parseSlices(ClusterDonutSpec.buildIconId(weights))!!

        assertEquals(3, slices.size)
        assertEquals(0, slices[0].slot)
        assertEquals(90f, slices[0].sweepAngle, 1e-3f)
        assertEquals(3, slices[1].slot)
        assertEquals(90f, slices[1].sweepAngle, 1e-3f)
        assertEquals(5, slices[2].slot)
        assertEquals(180f, slices[2].sweepAngle, 1e-3f)

        val totalSweep = slices.sumOf { it.sweepAngle.toDouble() }.toFloat()
        assertEquals(360f, totalSweep, 1e-3f)
    }

    @Test
    fun parseSlices_acceptsDecimalWeightStringsAndAllZeroFallback() {
        val decimalParts = MutableList(YearColorPalette.TOTAL_SLOTS) { "0.0" }.apply {
            this[0] = "5.0"
            this[2] = "5.0"
        }
        val decimalId = ClusterDonutSpec.ICON_PREFIX + decimalParts.joinToString("-")
        val decimalSlices = ClusterDonutSpec.parseSlices(decimalId)!!
        assertEquals(2, decimalSlices.size)
        assertEquals(180f, decimalSlices[0].sweepAngle, 1e-3f)
        assertEquals(180f, decimalSlices[1].sweepAngle, 1e-3f)

        val zeroId = ClusterDonutSpec.buildIconId(IntArray(YearColorPalette.TOTAL_SLOTS))
        val fallbackSlices = ClusterDonutSpec.parseSlices(zeroId)!!
        assertEquals(1, fallbackSlices.size)
        assertEquals(YearColorPalette.UNKNOWN_SLOT, fallbackSlices[0].slot)
        assertEquals(360f, fallbackSlices[0].sweepAngle, 1e-4f)
    }
}
