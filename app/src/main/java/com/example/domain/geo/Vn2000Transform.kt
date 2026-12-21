package com.example.domain.geo

import com.example.domain.model.BursaWolfParams
import com.example.domain.model.ControlPointCheck
import com.example.domain.model.GeoPoint
import com.example.domain.model.Vn2000Configuration
import com.example.domain.model.Vn2000ConversionResult
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Vn2000Transform {
    private const val WGS84_A = 6378137.0
    private const val WGS84_F = 1.0 / 298.257223563
    private const val WGS84_E2 = 2 * WGS84_F - WGS84_F * WGS84_F

    private const val ARC_SEC_TO_RAD = Math.PI / (180.0 * 3600.0)

    /**
     * Applies 3D geocentric Bursa-Wolf transformation (WGS84 -> VN-2000) and Transverse Mercator projection.
     * Note: Both WGS84 and VN-2000 share the WGS84 ellipsoid parameters (a=6378137, 1/f=298.257223563),
     * differing in datum origin/orientation via Bursa-Wolf parameters.
     */
    fun projectRaw(point: GeoPoint, config: Vn2000Configuration): Pair<Double, Double> {
        val shifted = applyBursaWolfInverseFromWgs84(point, config.datumParams)
        return projectTransverseMercator(
            point = shifted,
            centralMeridianDeg = config.centralMeridianDeg,
            scaleFactor = config.scaleFactor,
            falseEastingM = config.falseEastingM,
            falseNorthingM = config.falseNorthingM
        )
    }

    /**
     * Validates an explicit configuration against an independent surveyed control point.
     */
    fun evaluateControlPoint(config: Vn2000Configuration, control: ControlPointCheck): ControlPointCheck {
        val (e, n) = projectRaw(GeoPoint(control.wgs84Lat, control.wgs84Lng), config)
        val err = hypot(e - control.expectedEastingM, n - control.expectedNorthingM)
        return control.copy(
            measuredErrorM = err,
            passed = err <= control.maxToleranceM
        )
    }

    fun convertWgs84ToVn2000(point: GeoPoint, config: Vn2000Configuration): Vn2000ConversionResult {
        if (!config.isVerifiedAndReady()) {
            return Vn2000ConversionResult.Unverified("Chưa có cấu hình VN-2000 đã kiểm chứng")
        }
        val (e, n) = projectRaw(point, config)
        return Vn2000ConversionResult.Verified(
            eastingM = e,
            northingM = n,
            crsLabel = "${config.crsNameOrEpsg} (Múi ${config.zoneTypeDeg}°, KT trục ${config.centralMeridianDeg}°)",
            controlErrorM = config.controlPoint?.measuredErrorM ?: 0.0
        )
    }

    private fun applyBursaWolfInverseFromWgs84(point: GeoPoint, params: BursaWolfParams): GeoPoint {
        val phi = Math.toRadians(point.lat)
        val lambda = Math.toRadians(point.lng)
        val sinPhi = sin(phi)
        val cosPhi = cos(phi)
        val n = WGS84_A / sqrt(1.0 - WGS84_E2 * sinPhi * sinPhi)

        // Geocentric ECEF (h = 0)
        val x = n * cosPhi * cos(lambda)
        val y = n * cosPhi * sin(lambda)
        val z = n * (1.0 - WGS84_E2) * sinPhi

        // Inverse Bursa-Wolf (WGS84 -> local datum): subtract translation & small rotations
        val s = params.scalePpm * 1e-6
        val rx = params.rxArcSec * ARC_SEC_TO_RAD
        val ry = params.ryArcSec * ARC_SEC_TO_RAD
        val rz = params.rzArcSec * ARC_SEC_TO_RAD

        val dx = -params.dxMeters
        val dy = -params.dyMeters
        val dz = -params.dzMeters

        val xt = dx + (1.0 - s) * (x + rz * y - ry * z)
        val yt = dy + (1.0 - s) * (-rz * x + y + rx * z)
        val zt = dz + (1.0 - s) * (ry * x - rx * y + z)

        // Iterative geodetic latitude from ECEF
        val p = hypot(xt, yt)
        val lambdaOut = atan2(yt, xt)
        var phiOut = atan2(zt, p * (1.0 - WGS84_E2))
        repeat(6) {
            val sPhi = sin(phiOut)
            val nu = WGS84_A / sqrt(1.0 - WGS84_E2 * sPhi * sPhi)
            phiOut = atan2(zt + WGS84_E2 * nu * sPhi, p)
        }
        return GeoPoint(Math.toDegrees(phiOut), Math.toDegrees(lambdaOut))
    }

    private fun projectTransverseMercator(
        point: GeoPoint,
        centralMeridianDeg: Double,
        scaleFactor: Double,
        falseEastingM: Double,
        falseNorthingM: Double
    ): Pair<Double, Double> {
        val phi = Math.toRadians(point.lat)
        val lambda = Math.toRadians(point.lng)
        val lambda0 = Math.toRadians(centralMeridianDeg)
        val ep2 = WGS84_E2 / (1.0 - WGS84_E2)

        val sinPhi = sin(phi)
        val cosPhi = cos(phi)
        val tanPhi = if (cosPhi != 0.0) sinPhi / cosPhi else 0.0

        val n = WGS84_A / sqrt(1.0 - WGS84_E2 * sinPhi * sinPhi)
        val t = tanPhi * tanPhi
        val c = ep2 * cosPhi * cosPhi
        val bigA = cosPhi * (lambda - lambda0)
        val m = LocalMetricProjection.meridionalArc(phi)

        val easting = falseEastingM + scaleFactor * n * (
            bigA +
                (1.0 - t + c) * bigA.pow(3) / 6.0 +
                (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ep2) * bigA.pow(5) / 120.0
            )
        val northing = falseNorthingM + scaleFactor * (
            m + n * tanPhi * (
                bigA * bigA / 2.0 +
                    (5.0 - t + 9.0 * c + 4.0 * c * c) * bigA.pow(4) / 24.0 +
                    (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ep2) * bigA.pow(6) / 720.0
                )
            )
        return easting to northing
    }
}
