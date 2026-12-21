package com.example.domain.geo

import com.example.domain.model.GeoPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeodesicCalculator {
    private const val WGS84_A = 6378137.0
    private const val WGS84_F = 1.0 / 298.257223563
    private const val WGS84_B = WGS84_A * (1.0 - WGS84_F)
    private const val EARTH_MEAN_RADIUS_M = 6371008.8

    /**
     * WGS84 ellipsoidal geodesic distance using Vincenty's inverse formula,
     * falling back to Haversine only if points are nearly antipodal and fail to converge.
     */
    fun geodesicDistanceMeters(p1: GeoPoint, p2: GeoPoint): Double {
        if (p1.lat == p2.lat && p1.lng == p2.lng) return 0.0

        val phi1 = Math.toRadians(p1.lat)
        val phi2 = Math.toRadians(p2.lat)
        val l = Math.toRadians(p2.lng - p1.lng)

        val u1 = atan2((1.0 - WGS84_F) * sin(phi1), cos(phi1))
        val u2 = atan2((1.0 - WGS84_F) * sin(phi2), cos(phi2))
        val sinU1 = sin(u1)
        val cosU1 = cos(u1)
        val sinU2 = sin(u2)
        val cosU2 = cos(u2)

        var lambda = l
        var iterLimit = 200
        var sinLambda: Double
        var cosLambda: Double
        var sinSigma = 0.0
        var cosSigma = 0.0
        var sigma = 0.0
        var cosSqAlpha = 0.0
        var cos2SigmaM = 0.0

        do {
            sinLambda = sin(lambda)
            cosLambda = cos(lambda)
            val term1 = cosU2 * sinLambda
            val term2 = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
            sinSigma = sqrt(term1 * term1 + term2 * term2)
            if (sinSigma == 0.0) return 0.0
            cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            cosSqAlpha = 1.0 - sinAlpha * sinAlpha
            cos2SigmaM = if (cosSqAlpha != 0.0) {
                cosSigma - 2.0 * sinU1 * sinU2 / cosSqAlpha
            } else {
                0.0
            }
            val c = (WGS84_F / 16.0) * cosSqAlpha * (4.0 + WGS84_F * (4.0 - 3.0 * cosSqAlpha))
            val prevLambda = lambda
            lambda = l + (1.0 - c) * WGS84_F * sinAlpha * (
                sigma + c * sinSigma * (
                    cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM)
                )
            )
            if (abs(lambda - prevLambda) <= 1e-12) break
        } while (--iterLimit > 0)

        if (iterLimit == 0) {
            return haversineMeters(p1, p2)
        }

        val uSq = cosSqAlpha * (WGS84_A * WGS84_A - WGS84_B * WGS84_B) / (WGS84_B * WGS84_B)
        val bigA = 1.0 + (uSq / 16384.0) * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val bigB = (uSq / 1024.0) * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))
        val deltaSigma = bigB * sinSigma * (
            cos2SigmaM + (bigB / 4.0) * (
                cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                    (bigB / 6.0) * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                    (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
            )
        )
        return WGS84_B * bigA * (sigma - deltaSigma)
    }

    /**
     * Vincenty direct formula: moves from [start] along [bearingDeg] (clockwise from North)
     * by [distanceMeters] on the WGS84 ellipsoid.
     */
    fun destinationPoint(start: GeoPoint, bearingDeg: Double, distanceMeters: Double): GeoPoint {
        if (distanceMeters <= 0.0) return start
        val phi1 = Math.toRadians(start.lat)
        val lambda1 = Math.toRadians(start.lng)
        val alpha1 = Math.toRadians(bearingDeg)

        val sinAlpha1 = sin(alpha1)
        val cosAlpha1 = cos(alpha1)
        val tanU1 = (1.0 - WGS84_F) * kotlin.math.tan(phi1)
        val cosU1 = 1.0 / sqrt(1.0 + tanU1 * tanU1)
        val sinU1 = tanU1 * cosU1
        val sigma1 = atan2(tanU1, cosAlpha1)
        val sinAlpha = cosU1 * sinAlpha1
        val cosSqAlpha = 1.0 - sinAlpha * sinAlpha
        val uSq = cosSqAlpha * (WGS84_A * WGS84_A - WGS84_B * WGS84_B) / (WGS84_B * WGS84_B)
        val bigA = 1.0 + (uSq / 16384.0) * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val bigB = (uSq / 1024.0) * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))

        var sigma = distanceMeters / (WGS84_B * bigA)
        var sinSigma: Double
        var cosSigma: Double
        var cos2SigmaM: Double
        var iter = 0
        do {
            cos2SigmaM = cos(2.0 * sigma1 + sigma)
            sinSigma = sin(sigma)
            cosSigma = cos(sigma)
            val deltaSigma = bigB * sinSigma * (
                cos2SigmaM + (bigB / 4.0) * (
                    cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                        (bigB / 6.0) * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                        (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                )
            )
            val prevSigma = sigma
            sigma = distanceMeters / (WGS84_B * bigA) + deltaSigma
            if (abs(sigma - prevSigma) <= 1e-12) break
        } while (++iter < 100)

        val tmp = sinU1 * sinSigma - cosU1 * cosSigma * cosAlpha1
        val phi2 = atan2(
            sinU1 * cosSigma + cosU1 * sinSigma * cosAlpha1,
            (1.0 - WGS84_F) * sqrt(sinAlpha * sinAlpha + tmp * tmp)
        )
        val lambda = atan2(sinSigma * sinAlpha1, cosU1 * cosSigma - sinU1 * sinSigma * cosAlpha1)
        val c = (WGS84_F / 16.0) * cosSqAlpha * (4.0 + WGS84_F * (4.0 - 3.0 * cosSqAlpha))
        val l = lambda - (1.0 - c) * WGS84_F * sinAlpha * (
            sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM))
        )
        val lng2 = ((Math.toDegrees(lambda1 + l) + 540.0) % 360.0) - 180.0
        return GeoPoint(Math.toDegrees(phi2), lng2)
    }

    fun createGeodesicCircleRing(center: GeoPoint, radiusMeters: Double, steps: Int = 72): List<GeoPoint> {
        val ring = ArrayList<GeoPoint>(steps + 1)
        for (i in 0 until steps) {
            val bearing = i * 360.0 / steps
            ring.add(destinationPoint(center, bearing, radiusMeters))
        }
        ring.add(ring.first())
        return ring
    }

    fun geodesicPolylineLengthMeters(points: List<GeoPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until points.size - 1) {
            sum += geodesicDistanceMeters(points[i], points[i + 1])
        }
        return sum
    }

    private fun haversineMeters(p1: GeoPoint, p2: GeoPoint): Double {
        val dLat = Math.toRadians(p2.lat - p1.lat)
        val dLng = Math.toRadians(p2.lng - p1.lng)
        val lat1 = Math.toRadians(p1.lat)
        val lat2 = Math.toRadians(p2.lat)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_MEAN_RADIUS_M * c
    }

    fun formatDecimalCoord(value: Double): String = String.format(Locale.US, "%.6f", value)

    fun formatDms(value: Double, isLat: Boolean): String {
        val hemi = if (isLat) {
            if (value >= 0) "B" else "N"
        } else {
            if (value >= 0) "Đ" else "T"
        }
        val absVal = abs(value)
        val deg = absVal.toInt()
        val minFloat = (absVal - deg) * 60.0
        val min = minFloat.toInt()
        val sec = (minFloat - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%05.2f\" %s", deg, min, sec, hemi)
    }

    fun formatDistance(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format(Locale.US, "%.1f m (%.3f km)", meters, meters / 1000.0)
        } else {
            String.format(Locale.US, "%.2f m", meters)
        }
    }

    fun formatArea(sqMeters: Double): String {
        val ha = sqMeters / 10_000.0
        return String.format(Locale.US, "%.1f m² (%.4f ha)", sqMeters, ha)
    }
}
