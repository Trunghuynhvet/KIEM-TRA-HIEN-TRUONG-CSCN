package com.example.domain.model

enum class FacilityScale(val key: String, val labelVi: String) {
    LARGE("large", "Quy mô lớn"),
    MEDIUM("medium", "Quy mô vừa"),
    SMALL("small", "Quy mô nhỏ"),
    HOUSEHOLD("household", "Quy mô nông hộ"),
    UNSPECIFIED("unspecified", "Chưa xác định");

    companion object {
        fun fromKey(value: String?): FacilityScale {
            if (value == null) return UNSPECIFIED
            val norm = value.trim().lowercase()
            return when {
                norm in listOf("large", "quy mô lớn", "lon") -> LARGE
                norm in listOf("medium", "quy mô vừa", "vua") -> MEDIUM
                norm in listOf("small", "quy mô nhỏ", "nho") -> SMALL
                norm in listOf("household", "quy mô nông hộ", "nong ho") -> HOUSEHOLD
                else -> UNSPECIFIED
            }
        }
    }
}

enum class CscnCategory(
    val key: String,
    val labelVi: String,
    val largeScaleThresholdM: Double?,
    val groupLabelVi: String
) {
    WASTE_DOMESTIC(
        key = "xu_ly_chat_thai_sinh_hoat",
        labelVi = "Khu tập trung xử lý chất thải sinh hoạt",
        largeScaleThresholdM = 400.0,
        groupLabelVi = "Nhóm 400 m (Chất thải / Dân cư)"
    ),
    WASTE_INDUSTRIAL(
        key = "xu_ly_chat_thai_cong_nghiep",
        labelVi = "Khu tập trung xử lý chất thải công nghiệp",
        largeScaleThresholdM = 400.0,
        groupLabelVi = "Nhóm 400 m (Chất thải / Dân cư)"
    ),
    RESIDENTIAL_COMMUNITY(
        key = "khu_dan_cu",
        labelVi = "Cộng đồng dân cư / Khu dân cư",
        largeScaleThresholdM = 400.0,
        groupLabelVi = "Nhóm 400 m (Chất thải / Dân cư)"
    ),
    SCHOOL(
        key = "truong_hoc",
        labelVi = "Trường học",
        largeScaleThresholdM = 500.0,
        groupLabelVi = "Nhóm 500 m (Công cộng / Nguồn nước)"
    ),
    HOSPITAL(
        key = "benh_vien",
        labelVi = "Bệnh viện",
        largeScaleThresholdM = 500.0,
        groupLabelVi = "Nhóm 500 m (Công cộng / Nguồn nước)"
    ),
    MARKET(
        key = "cho",
        labelVi = "Chợ",
        largeScaleThresholdM = 500.0,
        groupLabelVi = "Nhóm 500 m (Công cộng / Nguồn nước)"
    ),
    COMMUNITY_WATER_SOURCE(
        key = "nguon_nuoc_sinh_hoat",
        labelVi = "Nguồn nước sinh hoạt cho cộng đồng dân cư",
        largeScaleThresholdM = 500.0,
        groupLabelVi = "Nhóm 500 m (Công cộng / Nguồn nước)"
    ),
    LIVESTOCK_FARM(
        key = "trang_trai_chan_nuoi",
        labelVi = "Trang trại chăn nuôi lân cận",
        largeScaleThresholdM = 50.0,
        groupLabelVi = "Nhóm 50 m (Trang trại chăn nuôi)"
    ),
    OTHER(
        key = "khac",
        labelVi = "Đối tượng khảo sát khác",
        largeScaleThresholdM = null,
        groupLabelVi = "Khác (chưa gán ngưỡng)"
    );

    companion object {
        fun fromKey(raw: String?): CscnCategory {
            if (raw.isNullOrBlank()) return OTHER
            val norm = raw.trim().lowercase()
            return when {
                norm in listOf("xu_ly_chat_thai_sinh_hoat", "domestic_waste", "chat_thai_sinh_hoat") -> WASTE_DOMESTIC
                norm in listOf("xu_ly_chat_thai_cong_nghiep", "industrial_waste", "chat_thai_cong_nghiep") -> WASTE_INDUSTRIAL
                norm in listOf("khu_dan_cu", "residential", "cong_dong_dan_cu", "dan_cu") -> RESIDENTIAL_COMMUNITY
                norm in listOf("truong_hoc", "school") -> SCHOOL
                norm in listOf("benh_vien", "hospital") -> HOSPITAL
                norm in listOf("cho", "market") -> MARKET
                norm in listOf("nguon_nuoc_sinh_hoat", "water_source", "tram_cap_nuoc") -> COMMUNITY_WATER_SOURCE
                norm in listOf("trang_trai_chan_nuoi", "livestock_farm", "farm", "cscn") -> LIVESTOCK_FARM
                else -> entries.firstOrNull { it.key == norm } ?: OTHER
            }
        }
    }
}

enum class GeometrySourceType(val key: String, val labelVi: String) {
    FIELD_MEASURED("field_measured", "Đo hiện trường"),
    VERIFIED_RECORD("verified_record", "Hồ sơ đã đối chiếu"),
    PERMITTED_MAP_ESTIMATE("permitted_map_estimate", "Ước tính trên bản đồ được phép sử dụng");

    companion object {
        fun fromKey(raw: String?): GeometrySourceType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.labelVi.equals(raw, ignoreCase = true) }
                ?: FIELD_MEASURED
    }
}

enum class OwnershipStatus(val key: String, val labelVi: String) {
    DIFFERENT_OWNER("different", "Khác chủ sở hữu"),
    SAME_OWNER("same", "Cùng chủ sở hữu"),
    UNVERIFIED("unverified", "Chưa xác minh");

    companion object {
        fun fromKey(raw: String?): OwnershipStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.labelVi.equals(raw, ignoreCase = true) }
                ?: UNVERIFIED
    }
}

enum class ComplianceStatus(val labelVi: String, val noteVi: String) {
    BELOW_THRESHOLD("Dưới ngưỡng", "Nhỏ hơn ngưỡng tham chiếu"),
    MEETS_THRESHOLD("Đạt ngưỡng", "Bằng hoặc trên ngưỡng"),
    NEEDS_CHECK("Cần kiểm tra", "Thiếu căn cứ, ước tính hoặc nằm trong dải sai số"),
    NOT_APPLICABLE("Không áp dụng", "Cùng chủ sở hữu hoặc ngoài phạm vi áp dụng quy tắc")
}

enum class CscnStep(val index: Int, val titleVi: String) {
    LOCATE_FACILITY(0, "1. Định vị"),
    SEARCH_SURROUNDINGS(1, "2. Tìm xung quanh"),
    VERIFY_AND_MEASURE(2, "3. Xác minh & Đo"),
    RESULTS_AND_EXPORT(3, "4. Kết quả & CSV")
}

data class CscnFacilityProfile(
    val projectId: String,
    val facilityName: String = "",
    val address: String = "",
    val scale: FacilityScale = FacilityScale.LARGE,
    val applyLargeScaleRulesWhenOther: Boolean = false,
    val ownerCode: String = "",
    val surveyDate: String = "",
    val center: GeoPoint? = null,
    val centerConfirmed: Boolean = false,
    val searchRadiusM: Int = 1500,
    val toleranceM: Double = 0.0,
    val fieldIsolationNotes: String = ""
)

data class CscnMeasuredShape(
    val id: String,
    val roleLabel: String, // e.g., "Chuồng nuôi / Khu chất thải" or "Tường rào / Ranh giới"
    val geometry: GeoGeometry,
    val sourceType: GeometrySourceType,
    val verificationDate: String,
    val recordCode: String
)

data class CscnDistanceMeasurement(
    val sourceGeomId: String,
    val targetGeomId: String,
    val rawDistanceM: Double,
    val endpoint1: GeoPoint,
    val endpoint2: GeoPoint,
    val methodLabelVi: String,
    val timestampMs: Long,
    val outOfLocalRange: Boolean = false
)

data class CscnTargetDossier(
    val featureId: String,
    val name: String,
    val address: String = "",
    val category: CscnCategory,
    val isPointOnly: Boolean,
    val shapes: List<CscnMeasuredShape>,
    val sourceType: GeometrySourceType,
    val verificationDate: String,
    val recordCode: String,
    val boundaryConfirmed: Boolean,
    val waterCommunityConfirmed: Boolean = false,
    val livestockActiveConfirmed: Boolean = false,
    val ownershipStatus: OwnershipStatus = OwnershipStatus.UNVERIFIED,
    val targetOwnerCode: String = "",
    val fieldNotes: String = "",
    val includedInDossier: Boolean = true,
    val outsideNewSearchRadius: Boolean = false,
    val searchDistanceFromCenterM: Double = 0.0,
    val measurement: CscnDistanceMeasurement? = null,
    val thresholdM: Double? = null,
    val complianceStatus: ComplianceStatus = ComplianceStatus.NEEDS_CHECK,
    val statusDetailVi: String = "",
    val linkedPlaceId: String? = null
)

data class PlacesCandidate(
    val placeId: String,
    val name: String,
    val types: List<String>,
    val address: String?,
    val pinPoint: GeoPoint,
    val distanceMeters: Double?,
    val querySource: String, // "Nearby Search" or "Text Search"
    val matchedLocalFeatureId: String? = null
)

data class SourceQueryStatus(
    val sourceName: String,
    val stateLabel: String,
    val isError: Boolean = false,
    val isLimited: Boolean = false
)
