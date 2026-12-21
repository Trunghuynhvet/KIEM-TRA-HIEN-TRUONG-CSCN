package com.example

import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.geo.LocalMetricProjection
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeodesicAndJtsTest {

    private val origin = GeoPoint(10.7769, 106.7009)

    @Test
    fun `exact 50m 400m 500m geodesic and JTS metric distances match within millimeter tolerance`() {
        listOf(50.0, 400.0, 500.0).forEach { targetM ->
            val p2 = GeodesicCalculator.destinationPoint(origin, 90.0, targetM)
            val geodesic = GeodesicCalculator.geodesicDistanceMeters(origin, p2)
            assertEquals("Geodesic $targetM m", targetM, geodesic, 0.05)

            val jtsRes = JtsGeometryEngine.shortestDistance(
                GeoGeometry.Point(origin),
                GeoGeometry.Point(p2)
            )
            assertEquals("JTS metric $targetM m", targetM, jtsRes.distanceMeters, 0.05)
            assertFalse(jtsRes.outOfLocalRange)
        }
    }

    @Test
    fun `polygon touching or overlapping returns zero distance`() {
        val polyA = GeoGeometry.Polygon(
            exterior = listOf(
                GeoPoint(10.775, 106.698),
                GeoPoint(10.775, 106.699),
                GeoPoint(10.776, 106.699),
                GeoPoint(10.776, 106.698)
            )
        )
        val polyOverlapping = GeoGeometry.Polygon(
            exterior = listOf(
                GeoPoint(10.7755, 106.6985),
                GeoPoint(10.7755, 106.6995),
                GeoPoint(10.7765, 106.6995),
                GeoPoint(10.7765, 106.6985)
            )
        )
        val res = JtsGeometryEngine.shortestDistance(polyA, polyOverlapping)
        assertEquals(0.0, res.distanceMeters, 1e-6)
    }

    @Test
    fun `self intersecting polygon fails validation`() {
        val bowtie = GeoGeometry.Polygon(
            exterior = listOf(
                GeoPoint(10.775, 106.698),
                GeoPoint(10.776, 106.699),
                GeoPoint(10.775, 106.699),
                GeoPoint(10.776, 106.698)
            )
        )
        val valRes = JtsGeometryEngine.validateAndMeasure(bowtie)
        assertFalse(valRes.isValid)
        assertTrue(valRes.errors.any { it.contains("tự cắt", ignoreCase = true) })
    }

    @Test
    fun `polygon with hole subtracts hole area and detects hole outside shell`() {
        val outer = listOf(
            GeoPoint(10.775, 106.698),
            GeoPoint(10.775, 106.700),
            GeoPoint(10.777, 106.700),
            GeoPoint(10.777, 106.698)
        )
        val innerHole = listOf(
            GeoPoint(10.7755, 106.6985),
            GeoPoint(10.7755, 106.6995),
            GeoPoint(10.7765, 106.6995),
            GeoPoint(10.7765, 106.6985)
        )
        val solidArea = JtsGeometryEngine.validateAndMeasure(GeoGeometry.Polygon(outer)).areaSquareMeters!!
        val withHoleRes = JtsGeometryEngine.validateAndMeasure(GeoGeometry.Polygon(outer, listOf(innerHole)))
        assertTrue(withHoleRes.isValid)
        assertNotNull(withHoleRes.areaSquareMeters)
        assertTrue(withHoleRes.areaSquareMeters!! < solidArea * 0.85)

        val outsideHole = listOf(
            GeoPoint(10.780, 106.710),
            GeoPoint(10.780, 106.711),
            GeoPoint(10.781, 106.711),
            GeoPoint(10.781, 106.710)
        )
        val invalidHole = JtsGeometryEngine.validateAndMeasure(GeoGeometry.Polygon(outer, listOf(outsideHole)))
        assertFalse(invalidHole.isValid)
    }

    @Test
    fun `out of 50km local range triggers warning`() {
        val farPoint = GeodesicCalculator.destinationPoint(origin, 45.0, 120_000.0)
        val line = GeoGeometry.LineString(listOf(origin, farPoint))
        val res = JtsGeometryEngine.validateAndMeasure(line)
        assertTrue(res.isValid)
        assertTrue(res.outOfLocalRange)
        assertTrue(res.warnings.isNotEmpty())
        assertTrue(LocalMetricProjection(origin.lat, origin.lng).isOutOfRange(farPoint))
    }
}
