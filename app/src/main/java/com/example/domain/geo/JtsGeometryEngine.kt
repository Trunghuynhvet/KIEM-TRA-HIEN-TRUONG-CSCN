package com.example.domain.geo

import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometryValidationResult
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.LinearRing
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.operation.distance.DistanceOp
import org.locationtech.jts.operation.valid.IsValidOp

object JtsGeometryEngine {
    private val geometryFactory = GeometryFactory()

    data class ShortestDistanceResult(
        val distanceMeters: Double,
        val endpoint1: GeoPoint,
        val endpoint2: GeoPoint,
        val outOfLocalRange: Boolean,
        val methodLabel: String = LocalMetricProjection.METHOD_DESCRIPTION
    )

    fun computeOrigin(geometries: List<GeoGeometry>): GeoPoint {
        val all = geometries.flatMap { it.allPoints() }.filter { it.isValidWgs84() }
        if (all.isEmpty()) return GeoPoint(10.7769, 106.7009)
        val avgLat = all.map { it.lat }.average()
        val avgLng = all.map { it.lng }.average()
        return GeoPoint(avgLat, avgLng)
    }

    fun validateAndMeasure(geometry: GeoGeometry): GeometryValidationResult {
        val allPts = geometry.allPoints()
        if (allPts.isEmpty()) {
            return GeometryValidationResult(isValid = false, errors = listOf("Hình học không có tọa độ."))
        }
        if (allPts.any { !it.isValidWgs84() }) {
            return GeometryValidationResult(
                isValid = false,
                errors = listOf("Tọa độ nằm ngoài phạm vi WGS84 hợp lệ (Vĩ độ [-90, 90], Kinh độ [-180, 180]).")
            )
        }

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        when (geometry) {
            is GeoGeometry.Point -> {
                return GeometryValidationResult(
                    isValid = true,
                    measurementMethod = "Tọa độ điểm WGS84"
                )
            }
            is GeoGeometry.MultiPoint -> {
                if (geometry.points.isEmpty()) errors.add("MultiPoint rỗng.")
                return GeometryValidationResult(
                    isValid = errors.isEmpty(),
                    errors = errors,
                    measurementMethod = "Tập điểm WGS84"
                )
            }
            is GeoGeometry.LineString -> {
                val distinct = distinctPointsCount(geometry.points)
                if (distinct < 2) errors.add("Đường cần ít nhất 2 đỉnh phân biệt.")
            }
            is GeoGeometry.MultiLineString -> {
                if (geometry.lines.isEmpty()) errors.add("Đa đường rỗng.")
                geometry.lines.forEachIndexed { idx, line ->
                    if (distinctPointsCount(line) < 2) errors.add("Nhánh đường ${idx + 1} cần ít nhất 2 đỉnh phân biệt.")
                }
            }
            is GeoGeometry.Polygon -> {
                validatePolygonRings(geometry, errors)
            }
            is GeoGeometry.MultiPolygon -> {
                if (geometry.polygons.isEmpty()) errors.add("Đa vùng rỗng.")
                geometry.polygons.forEachIndexed { idx, poly ->
                    val subErrors = mutableListOf<String>()
                    validatePolygonRings(poly, subErrors)
                    subErrors.forEach { errors.add("Vùng ${idx + 1}: $it") }
                }
            }
        }

        if (errors.isNotEmpty()) {
            return GeometryValidationResult(isValid = false, errors = errors)
        }

        val origin = computeOrigin(listOf(geometry))
        val projection = LocalMetricProjection(origin.lat, origin.lng)
        val outOfRange = allPts.any { projection.isOutOfRange(it) }
        if (outOfRange) {
            warnings.add("Dữ liệu vượt quá phạm vi hỗ trợ 50 km của hệ chiếu cục bộ; độ chính xác có thể giảm.")
        }

        val jtsGeom = runCatching { toJtsGeometry(geometry, projection) }.getOrElse {
            return GeometryValidationResult(
                isValid = false,
                errors = listOf("Không thể dựng hình học JTS: ${it.message ?: "lỗi cấu trúc"}")
            )
        }

        val validOp = IsValidOp(jtsGeom)
        if (!validOp.isValid) {
            val err = validOp.validationError
            val viMsg = when (err?.errorType) {
                org.locationtech.jts.operation.valid.TopologyValidationError.SELF_INTERSECTION,
                org.locationtech.jts.operation.valid.TopologyValidationError.RING_SELF_INTERSECTION ->
                    "Vòng đa giác bị tự cắt."
                org.locationtech.jts.operation.valid.TopologyValidationError.HOLE_OUTSIDE_SHELL ->
                    "Lỗ (hole) nằm ngoài đường bao ngoài của vùng."
                org.locationtech.jts.operation.valid.TopologyValidationError.NESTED_HOLES ->
                    "Các lỗ trong vùng lồng vào nhau không hợp lệ."
                org.locationtech.jts.operation.valid.TopologyValidationError.TOO_FEW_POINTS ->
                    "Số đỉnh không đủ để tạo hình học hợp lệ."
                else -> "Hình học không hợp lệ (${err?.message ?: "lỗi tôpô"})."
            }
            return GeometryValidationResult(
                isValid = false,
                errors = listOf(viMsg),
                warnings = warnings,
                outOfLocalRange = outOfRange
            )
        }

        return when (geometry) {
            is GeoGeometry.LineString -> {
                val geodesicLen = GeodesicCalculator.geodesicPolylineLengthMeters(geometry.points)
                GeometryValidationResult(
                    isValid = true,
                    warnings = warnings,
                    lengthMeters = geodesicLen,
                    measurementMethod = "Trắc địa WGS84 (Vincenty)",
                    outOfLocalRange = outOfRange
                )
            }
            is GeoGeometry.MultiLineString -> {
                val geodesicLen = geometry.lines.sumOf { GeodesicCalculator.geodesicPolylineLengthMeters(it) }
                GeometryValidationResult(
                    isValid = true,
                    warnings = warnings,
                    lengthMeters = geodesicLen,
                    measurementMethod = "Trắc địa WGS84 (Vincenty)",
                    outOfLocalRange = outOfRange
                )
            }
            is GeoGeometry.Polygon, is GeoGeometry.MultiPolygon -> {
                val perimeter = computeClosedRingsGeodesicPerimeter(geometry)
                val area = jtsGeom.area
                GeometryValidationResult(
                    isValid = true,
                    warnings = warnings,
                    perimeterMeters = perimeter,
                    areaSquareMeters = area,
                    measurementMethod = LocalMetricProjection.METHOD_DESCRIPTION,
                    outOfLocalRange = outOfRange
                )
            }
            else -> GeometryValidationResult(isValid = true, warnings = warnings, outOfLocalRange = outOfRange)
        }
    }

    private fun validatePolygonRings(poly: GeoGeometry.Polygon, errors: MutableList<String>) {
        if (distinctPointsCount(poly.exterior) < 3) {
            errors.add("Đường bao vùng cần ít nhất 3 đỉnh phân biệt.")
        }
        poly.holes.forEachIndexed { idx, hole ->
            if (distinctPointsCount(hole) < 3) {
                errors.add("Lỗ thứ ${idx + 1} cần ít nhất 3 đỉnh phân biệt.")
            }
        }
    }

    private fun computeClosedRingsGeodesicPerimeter(geometry: GeoGeometry): Double {
        fun ringLen(ring: List<GeoPoint>): Double {
            if (ring.size < 2) return 0.0
            val closed = ensureClosedRing(ring)
            return GeodesicCalculator.geodesicPolylineLengthMeters(closed)
        }
        return when (geometry) {
            is GeoGeometry.Polygon -> ringLen(geometry.exterior) + geometry.holes.sumOf { ringLen(it) }
            is GeoGeometry.MultiPolygon -> geometry.polygons.sumOf {
                ringLen(it.exterior) + it.holes.sumOf { h -> ringLen(h) }
            }
            else -> 0.0
        }
    }

    fun shortestDistance(geomA: GeoGeometry, geomB: GeoGeometry): ShortestDistanceResult {
        val origin = computeOrigin(listOf(geomA, geomB))
        val projection = LocalMetricProjection(origin.lat, origin.lng)
        val allPts = geomA.allPoints() + geomB.allPoints()
        val outOfRange = allPts.any { projection.isOutOfRange(it) }

        val jtsA = toJtsGeometry(geomA, projection)
        val jtsB = toJtsGeometry(geomB, projection)

        val distOp = DistanceOp(jtsA, jtsB)
        val distanceM = distOp.distance()
        val nearest = distOp.nearestPoints()
        val ep1 = projection.toWgs84(nearest[0].x, nearest[0].y)
        val ep2 = projection.toWgs84(nearest[1].x, nearest[1].y)

        return ShortestDistanceResult(
            distanceMeters = distanceM,
            endpoint1 = ep1,
            endpoint2 = ep2,
            outOfLocalRange = outOfRange,
            methodLabel = LocalMetricProjection.METHOD_DESCRIPTION
        )
    }

    fun toJtsGeometry(geometry: GeoGeometry, projection: LocalMetricProjection): Geometry {
        return when (geometry) {
            is GeoGeometry.Point -> {
                val xy = projection.toMetric(geometry.point)
                geometryFactory.createPoint(Coordinate(xy.x, xy.y))
            }
            is GeoGeometry.LineString -> {
                val coords = geometry.points.map {
                    val xy = projection.toMetric(it)
                    Coordinate(xy.x, xy.y)
                }.toTypedArray()
                geometryFactory.createLineString(coords)
            }
            is GeoGeometry.Polygon -> toJtsPolygon(geometry, projection)
            is GeoGeometry.MultiPoint -> {
                val pts = geometry.points.map {
                    val xy = projection.toMetric(it)
                    geometryFactory.createPoint(Coordinate(xy.x, xy.y))
                }.toTypedArray()
                geometryFactory.createMultiPoint(pts)
            }
            is GeoGeometry.MultiLineString -> {
                val lines = geometry.lines.map { line ->
                    val coords = line.map {
                        val xy = projection.toMetric(it)
                        Coordinate(xy.x, xy.y)
                    }.toTypedArray()
                    geometryFactory.createLineString(coords)
                }.toTypedArray()
                geometryFactory.createMultiLineString(lines)
            }
            is GeoGeometry.MultiPolygon -> {
                val polys = geometry.polygons.map { toJtsPolygon(it, projection) }.toTypedArray()
                geometryFactory.createMultiPolygon(polys)
            }
        }
    }

    private fun toJtsPolygon(poly: GeoGeometry.Polygon, projection: LocalMetricProjection): Polygon {
        val shell = toLinearRing(poly.exterior, projection)
        val holes = poly.holes.map { toLinearRing(it, projection) }.toTypedArray()
        return geometryFactory.createPolygon(shell, holes)
    }

    private fun toLinearRing(ring: List<GeoPoint>, projection: LocalMetricProjection): LinearRing {
        val closed = ensureClosedRing(ring)
        val coords = closed.map {
            val xy = projection.toMetric(it)
            Coordinate(xy.x, xy.y)
        }.toTypedArray()
        return geometryFactory.createLinearRing(coords)
    }

    fun ensureClosedRing(ring: List<GeoPoint>): List<GeoPoint> {
        if (ring.isEmpty()) return ring
        val first = ring.first()
        val last = ring.last()
        return if (first.lat == last.lat && first.lng == last.lng) ring else ring + first
    }

    private fun distinctPointsCount(points: List<GeoPoint>): Int {
        return points.distinctBy { "${it.lat},${it.lng}" }.size
    }
}
