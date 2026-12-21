package com.example.domain.geo

import com.example.domain.model.GeoPoint
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Local Tangent Transverse Mercator projection on the WGS84 ellipsoid centered at (originLat, originLng).
 * Accurate to sub-centimeter level within 50 km of the local origin.
 */
class LocalMetricProjection(
    val originLat: Double,
    val originLng: Double
) {
    companion object {
        const val MAX_LOCAL_RANGE_METERS = 50_000.0
        const val METHOD_DESCRIPTION = "Hệ chiếu cục bộ mét (Transverse Mercator WGS84, phạm vi ≤ 50 km)"

        private const val A = 6378137.0
        private const val F = 1.0 / 298.257223563
        private const val E2 = 2 * F - F * F
        private const val EP2 = E2 / (1.0 - E2)

        fun meridionalArc(phi: Double): Double {
            val e4 = E2 * E2
            val e6 = e4 * E2
            val a0 = 1.0 - E2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0
            val a2 = 3.0 / 8.0 * (E2 + e4 / 4.0 + 15.0 * e6 / 128.0)
            val a4 = 15.0 / 256.0 * (e4 + 3.0 * e6 / 4.0)
            val a6 = 35.0 * e6 / 3072.0
            return A * (a0 * phi - a2 * sin(2 * phi) + a4 * sin(4 * phi) - a6 * sin(6 * phi))
        }
    }

    private val phi0 = Math.toRadians(originLat)
    private val lambda0 = Math.toRadians(originLng)
    private val m0 = meridionalArc(phi0)

    data class MetricXY(val x: Double, val y: Double)

    fun toMetric(point: GeoPoint): MetricXY {
        val phi = Math.toRadians(point.lat)
        val lambda = Math.toRadians(point.lng)
        val sinPhi = sin(phi)
        val cosPhi = cos(phi)
        val tanPhi = if (cosPhi != 0.0) sinPhi / cosPhi else 0.0

        val n = A / sqrt(1.0 - E2 * sinPhi * sinPhi)
        val t = tanPhi * tanPhi
        val c = EP2 * cosPhi * cosPhi
        val bigA = cosPhi * (lambda - lambda0)
        val m = meridionalArc(phi)

        val x = n * (
            bigA +
                (1.0 - t + c) * bigA.pow(3) / 6.0 +
                (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * EP2) * bigA.pow(5) / 120.0
            )
        val y = (m - m0) + n * tanPhi * (
            bigA * bigA / 2.0 +
                (5.0 - t + 9.0 * c + 4.0 * c * c) * bigA.pow(4) / 24.0 +
                (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * EP2) * bigA.pow(6) / 720.0
            )
        return MetricXY(x, y)
    }

    fun toWgs84(x: Double, y: Double): GeoPoint {
        val m = m0 + y
        val mu = m / (A * (1.0 - E2 / 4.0 - 3.0 * E2 * E2 / 64.0 - 5.0 * E2 * E2 * E2 / 256.0))
        val e1 = (1.0 - sqrt(1.0 - E2)) / (1.0 + sqrt(1.0 - E2))
        val phi1 = mu +
            (3.0 * e1 / 2.0 - 27.0 * e1.pow(3) / 32.0) * sin(2 * mu) +
            (21.0 * e1 * e1 / 16.0 - 55.0 * e1.pow(4) / 32.0) * sin(4 * mu) +
            (151.0 * e1.pow(3) / 96.0) * sin(6 * mu) +
            (1097.0 * e1.pow(4) / 512.0) * sin(8 * mu)

        val sinPhi1 = sin(phi1)
        val cosPhi1 = cos(phi1)
        val tanPhi1 = tan(phi1)

        val n1 = A / sqrt(1.0 - E2 * sinPhi1 * sinPhi1)
        val r1 = A * (1.0 - E2) / (1.0 - E2 * sinPhi1 * sinPhi1).pow(1.5)
        val t1 = tanPhi1 * tanPhi1
        val c1 = EP2 * cosPhi1 * cosPhi1
        val d = x / n1

        val phi = phi1 - (n1 * tanPhi1 / r1) * (
            d * d / 2.0 -
                (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * EP2) * d.pow(4) / 24.0 +
                (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * EP2 - 3.0 * c1 * c1) * d.pow(6) / 720.0
            )
        val lambda = lambda0 + (
            d -
                (1.0 + 2.0 * t1 + c1) * d.pow(3) / 6.0 +
                (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * EP2 + 24.0 * t1 * t1) * d.pow(5) / 120.0
            ) / cosPhi1

        return GeoPoint(Math.toDegrees(phi), Math.toDegrees(lambda))
    }

    fun isOutOfRange(point: GeoPoint): Boolean {
        val dist = GeodesicCalculator.geodesicDistanceMeters(GeoPoint(originLat, originLng), point)
        return dist > MAX_LOCAL_RANGE_METERS
    }
}
