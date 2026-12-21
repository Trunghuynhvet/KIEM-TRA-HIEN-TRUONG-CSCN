package com.example.domain.model

data class BursaWolfParams(
    val dxMeters: Double = 0.0,
    val dyMeters: Double = 0.0,
    val dzMeters: Double = 0.0,
    val rxArcSec: Double = 0.0,
    val ryArcSec: Double = 0.0,
    val rzArcSec: Double = 0.0,
    val scalePpm: Double = 0.0
) {
    fun isConfigured(): Boolean =
        dxMeters != 0.0 || dyMeters != 0.0 || dzMeters != 0.0 ||
            rxArcSec != 0.0 || ryArcSec != 0.0 || rzArcSec != 0.0 || scalePpm != 0.0
}

data class ControlPointCheck(
    val label: String,
    val wgs84Lat: Double,
    val wgs84Lng: Double,
    val expectedEastingM: Double,
    val expectedNorthingM: Double,
    val maxToleranceM: Double = 1.0,
    val measuredErrorM: Double? = null,
    val passed: Boolean = false
)

data class Vn2000Configuration(
    val crsNameOrEpsg: String = "",
    val zoneTypeDeg: Int = 3, // 3 or 6 degree zone
    val centralMeridianDeg: Double = 105.75,
    val scaleFactor: Double = 0.9999,
    val falseEastingM: Double = 500_000.0,
    val falseNorthingM: Double = 0.0,
    val datumParams: BursaWolfParams = BursaWolfParams(),
    val controlPoint: ControlPointCheck? = null
) {
    fun isVerifiedAndReady(): Boolean =
        crsNameOrEpsg.isNotBlank() &&
            datumParams.isConfigured() &&
            controlPoint?.passed == true
}

sealed class Vn2000ConversionResult {
    data class Verified(
        val eastingM: Double,
        val northingM: Double,
        val crsLabel: String,
        val controlErrorM: Double
    ) : Vn2000ConversionResult()

    data class Unverified(
        val message: String = "Chưa có cấu hình VN-2000 đã kiểm chứng"
    ) : Vn2000ConversionResult()
}
