package com.example.domain.model

data class GeoPoint(
    val lat: Double,
    val lng: Double
) {
    fun isValidWgs84(): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0
}

enum class GeometryType(val geoJsonName: String, val displayVi: String) {
    POINT("Point", "Điểm"),
    LINE_STRING("LineString", "Đường"),
    POLYGON("Polygon", "Vùng"),
    MULTI_POINT("MultiPoint", "Đa điểm"),
    MULTI_LINE_STRING("MultiLineString", "Đa đường"),
    MULTI_POLYGON("MultiPolygon", "Đa vùng");

    companion object {
        fun fromGeoJsonName(name: String): GeometryType? =
            entries.firstOrNull { it.geoJsonName.equals(name, ignoreCase = true) }
    }
}

sealed class GeoGeometry {
    abstract val type: GeometryType

    data class Point(val point: GeoPoint) : GeoGeometry() {
        override val type: GeometryType = GeometryType.POINT
    }

    data class LineString(val points: List<GeoPoint>) : GeoGeometry() {
        override val type: GeometryType = GeometryType.LINE_STRING
    }

    /**
     * Polygon with exterior ring and optional interior holes.
     * Rings are stored without or with closing vertex; normalization ensures closure for GeoJSON/JTS.
     */
    data class Polygon(
        val exterior: List<GeoPoint>,
        val holes: List<List<GeoPoint>> = emptyList()
    ) : GeoGeometry() {
        override val type: GeometryType = GeometryType.POLYGON
    }

    data class MultiPoint(val points: List<GeoPoint>) : GeoGeometry() {
        override val type: GeometryType = GeometryType.MULTI_POINT
    }

    data class MultiLineString(val lines: List<List<GeoPoint>>) : GeoGeometry() {
        override val type: GeometryType = GeometryType.MULTI_LINE_STRING
    }

    data class MultiPolygon(val polygons: List<Polygon>) : GeoGeometry() {
        override val type: GeometryType = GeometryType.MULTI_POLYGON
    }

    fun allPoints(): List<GeoPoint> = when (this) {
        is Point -> listOf(point)
        is LineString -> points
        is Polygon -> exterior + holes.flatten()
        is MultiPoint -> points
        is MultiLineString -> lines.flatten()
        is MultiPolygon -> polygons.flatMap { it.exterior + it.holes.flatten() }
    }
}

enum class FeatureRole(val key: String, val labelVi: String) {
    SOURCE("source", "Nguồn (CSCN)"),
    TARGET("target", "Đối tượng cần kiểm tra"),
    REFERENCE("reference", "Tham chiếu"),
    NONE("", "Khảo sát chung");

    companion object {
        fun fromKey(key: String?): FeatureRole =
            entries.firstOrNull { it.key.equals(key ?: "", ignoreCase = true) } ?: NONE
    }
}

data class SurveyFeature(
    val id: String,
    val projectId: String,
    val layerId: String,
    val featureCode: String,
    val name: String,
    val role: FeatureRole,
    val category: String?,
    val geometry: GeoGeometry,
    val properties: Map<String, Any?> = emptyMap(),
    val boundaryConfirmed: Boolean = false,
    val verificationSource: String? = null,
    val verificationDate: String? = null,
    val recordCode: String? = null,
    val ownerId: String? = null,
    val ownerStatus: String? = null,
    val notes: String? = null,
    val statusLabel: String = "Đã lưu",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SurveyLayer(
    val id: String,
    val projectId: String,
    val layerId: String,
    val name: String,
    val colorHex: String,
    val visible: Boolean = true,
    val displayOrder: Int = 0
)

data class DemoExpectedCheck(
    val featureId: String,
    val expectedDistanceM: Double?,
    val toleranceM: Double?,
    val expectedStatus: String?
)

data class DemoMetadata(
    val thresholdsM: Map<String, Double> = emptyMap(),
    val selectionRadiusM: Double? = null,
    val sampleSiteName: String? = null,
    val sampleSiteAddress: String? = null,
    val sampleSiteScale: String? = null,
    val sampleSiteOwnerCode: String? = null,
    val sampleSiteCenter: GeoPoint? = null,
    val expectedSearchSets: Map<Int, List<String>> = emptyMap(),
    val expectedChecks: List<DemoExpectedCheck> = emptyList(),
    val rawJson: String? = null
)

data class SurveyProject(
    val id: String,
    val name: String,
    val description: String,
    val isSample: Boolean = false,
    val sampleSignature: String? = null,
    val demoMetadata: DemoMetadata? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class GpsFix(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val timestampMs: Long,
    val provider: String = "GPS"
) {
    fun isStale(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - timestampMs) > 30_000L

    fun isLowAccuracy(): Boolean = accuracyMeters > 20f
}

data class TrackSample(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val timestampMs: Long,
    val segmentIndex: Int
)

enum class TrackRecordingState {
    IDLE,
    RECORDING,
    PAUSED
}

data class GeometryValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val lengthMeters: Double? = null,
    val perimeterMeters: Double? = null,
    val areaSquareMeters: Double? = null,
    val measurementMethod: String = "",
    val outOfLocalRange: Boolean = false
)
