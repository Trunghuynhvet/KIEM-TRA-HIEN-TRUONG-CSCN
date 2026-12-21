package com.example.domain.cscn

import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.model.ComplianceStatus
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnDistanceMeasurement
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnMeasuredShape
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FacilityScale
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.OwnershipStatus
import kotlin.math.abs

object CscnComplianceEngine {

    const val CIRCULAR_REFERENCE_LABEL =
        "Điều 5 Thông tư 23/2019/TT-BNNPTNT (khoản 2, 3, 4 sửa đổi bởi khoản 4 Điều 1 Thông tư 18/2023/TT-BNNPTNT)"

    fun evaluateTarget(
        facility: CscnFacilityProfile,
        sourceShapes: List<CscnMeasuredShape>,
        target: CscnTargetDossier,
        customThresholdsM: Map<String, Double> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): CscnTargetDossier {
        val searchDist = computeSearchDistanceFromCenter(facility.center, target)
        val outsideRadius = facility.center != null && searchDist > facility.searchRadiusM.toDouble()

        val applicableThreshold = resolveThreshold(
            category = target.category,
            facility = facility,
            customThresholdsM = customThresholdsM
        )

        val validSourceShapes = sourceShapes.filter { it.geometry.allPoints().isNotEmpty() }
        val validTargetShapes = target.shapes.filter { it.geometry.allPoints().isNotEmpty() }

        // Measure distance
        val measurement = computeShortestMeasurement(
            facilityCenter = facility.center,
            sourceShapes = validSourceShapes,
            target = target,
            targetShapes = validTargetShapes,
            nowMs = nowMs
        )

        val (status, detail) = determineComplianceStatus(
            facility = facility,
            sourceShapes = validSourceShapes,
            target = target,
            measurement = measurement,
            thresholdM = applicableThreshold
        )

        return target.copy(
            searchDistanceFromCenterM = searchDist,
            outsideNewSearchRadius = outsideRadius,
            measurement = measurement,
            thresholdM = applicableThreshold,
            complianceStatus = status,
            statusDetailVi = detail
        )
    }

    fun resolveThreshold(
        category: CscnCategory,
        facility: CscnFacilityProfile,
        customThresholdsM: Map<String, Double> = emptyMap()
    ): Double? {
        val rulesActive = facility.scale == FacilityScale.LARGE || facility.applyLargeScaleRulesWhenOther
        if (!rulesActive) return null
        return customThresholdsM[category.key] ?: category.largeScaleThresholdM
    }

    private fun computeSearchDistanceFromCenter(
        center: GeoPoint?,
        target: CscnTargetDossier
    ): Double {
        if (center == null) return 0.0
        val centerGeom = GeoGeometry.Point(center)
        val shapes = target.shapes
        if (shapes.isEmpty()) return 0.0
        return shapes.minOf { shape ->
            when (val g = shape.geometry) {
                is GeoGeometry.Point -> GeodesicCalculator.geodesicDistanceMeters(center, g.point)
                else -> JtsGeometryEngine.shortestDistance(centerGeom, g).distanceMeters
            }
        }
    }

    private fun computeShortestMeasurement(
        facilityCenter: GeoPoint?,
        sourceShapes: List<CscnMeasuredShape>,
        target: CscnTargetDossier,
        targetShapes: List<CscnMeasuredShape>,
        nowMs: Long
    ): CscnDistanceMeasurement? {
        if (targetShapes.isEmpty()) return null

        // If source shapes exist, use shortest edge-to-edge across ALL source & target shapes;
        // otherwise if only facility center is available, measure from center point.
        val effectiveSources = if (sourceShapes.isNotEmpty()) {
            sourceShapes
        } else if (facilityCenter != null) {
            listOf(
                CscnMeasuredShape(
                    id = "facility-center",
                    roleLabel = "Tâm cơ sở",
                    geometry = GeoGeometry.Point(facilityCenter),
                    sourceType = GeometrySourceType.FIELD_MEASURED,
                    verificationDate = "",
                    recordCode = ""
                )
            )
        } else {
            return null
        }

        var bestSrc: CscnMeasuredShape? = null
        var bestTgt: CscnMeasuredShape? = null
        var bestResult: JtsGeometryEngine.ShortestDistanceResult? = null

        for (src in effectiveSources) {
            for (tgt in targetShapes) {
                val res = JtsGeometryEngine.shortestDistance(src.geometry, tgt.geometry)
                if (bestResult == null || res.distanceMeters < bestResult.distanceMeters) {
                    bestResult = res
                    bestSrc = src
                    bestTgt = tgt
                }
            }
        }

        if (bestResult == null || bestSrc == null || bestTgt == null) return null

        val hasEstimate = bestSrc.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE ||
            bestTgt.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE ||
            target.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE

        val methodLabel = when {
            target.isPointOnly || bestTgt.geometry is GeoGeometry.Point -> "Ước tính từ tâm đến ghim"
            sourceShapes.isEmpty() -> "Ước tính từ tâm đến ranh giới"
            hasEstimate -> "Ước tính theo ranh giới"
            else -> "Đo mép gần nhất (JTS trên hệ chiếu cục bộ mét)"
        }

        return CscnDistanceMeasurement(
            sourceGeomId = bestSrc.id,
            targetGeomId = bestTgt.id,
            rawDistanceM = bestResult.distanceMeters,
            endpoint1 = bestResult.endpoint1,
            endpoint2 = bestResult.endpoint2,
            methodLabelVi = methodLabel,
            timestampMs = nowMs,
            outOfLocalRange = bestResult.outOfLocalRange
        )
    }

    private fun determineComplianceStatus(
        facility: CscnFacilityProfile,
        sourceShapes: List<CscnMeasuredShape>,
        target: CscnTargetDossier,
        measurement: CscnDistanceMeasurement?,
        thresholdM: Double?
    ): Pair<ComplianceStatus, String> {
        val rulesActive = facility.scale == FacilityScale.LARGE || facility.applyLargeScaleRulesWhenOther
        if (!rulesActive) {
            return ComplianceStatus.NEEDS_CHECK to
                "Quy mô cơ sở (${facility.scale.labelVi}): chỉ khảo sát/đo, cần chọn bộ quy tắc áp dụng để đối chiếu."
        }

        if (target.category == CscnCategory.OTHER || thresholdM == null) {
            return ComplianceStatus.NEEDS_CHECK to "Nhóm đối tượng chưa có ngưỡng tham chiếu."
        }

        // Check livestock 50 m ownership rules and contradiction FIRST
        if (target.category == CscnCategory.LIVESTOCK_FARM) {
            val srcOwner = facility.ownerCode.trim()
            val tgtOwner = target.targetOwnerCode.trim()
            if (srcOwner.isNotEmpty() && tgtOwner.isNotEmpty()) {
                val codesMatch = srcOwner.equals(tgtOwner, ignoreCase = true)
                if (codesMatch && target.ownershipStatus == OwnershipStatus.DIFFERENT_OWNER) {
                    return ComplianceStatus.NEEDS_CHECK to
                        "Mâu thuẫn mã chủ sở hữu (hai bên trùng mã '$srcOwner' nhưng chọn Khác chủ) — cần rà soát lại."
                }
                if (!codesMatch && target.ownershipStatus == OwnershipStatus.SAME_OWNER) {
                    return ComplianceStatus.NEEDS_CHECK to
                        "Mâu thuẫn mã chủ sở hữu (khác mã '$srcOwner' vs '$tgtOwner' nhưng chọn Cùng chủ) — cần rà soát lại."
                }
            }
            if (!target.livestockActiveConfirmed) {
                return ComplianceStatus.NEEDS_CHECK to "Chưa xác minh hoạt động chăn nuôi thực tế của trang trại lân cận."
            }
            when (target.ownershipStatus) {
                OwnershipStatus.SAME_OWNER -> {
                    return ComplianceStatus.NOT_APPLICABLE to
                        "Cùng chủ sở hữu — không áp dụng ngưỡng khoảng cách 50 m giữa hai trang trại."
                }
                OwnershipStatus.UNVERIFIED -> {
                    return ComplianceStatus.NEEDS_CHECK to "Tình trạng chủ sở hữu chưa xác minh."
                }
                OwnershipStatus.DIFFERENT_OWNER -> Unit
            }
        }

        // Water source confirmation
        if (target.category == CscnCategory.COMMUNITY_WATER_SOURCE && !target.waterCommunityConfirmed) {
            return ComplianceStatus.NEEDS_CHECK to
                "Cần xác minh mục đích cấp nước sinh hoạt cho cộng đồng dân cư trước khi đối chiếu."
        }

        // Check geometry & source validity
        if (measurement == null || sourceShapes.isEmpty() || target.shapes.isEmpty()) {
            return ComplianceStatus.NEEDS_CHECK to
                "Thiếu hình đo chuồng nuôi/khu chứa chất thải cơ sở hoặc ranh giới đối tượng."
        }

        if (target.isPointOnly || target.shapes.all { it.geometry is GeoGeometry.Point }) {
            return ComplianceStatus.NEEDS_CHECK to
                "Mới có tọa độ ghim (Ước tính từ tâm đến ghim) — cần đo ranh giới thực tế."
        }

        val hasEstimatedShape = sourceShapes.any { it.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE } ||
            target.shapes.any { it.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE } ||
            target.sourceType == GeometrySourceType.PERMITTED_MAP_ESTIMATE
        if (hasEstimatedShape) {
            return ComplianceStatus.NEEDS_CHECK to
                "Hình đo ước tính từ bản đồ (Ước tính theo ranh giới) — cần xác minh thực địa."
        }

        if (!target.boundaryConfirmed) {
            return ComplianceStatus.NEEDS_CHECK to "Ranh giới đối tượng chưa được xác nhận đủ căn cứ."
        }

        if (measurement.outOfLocalRange) {
            return ComplianceStatus.NEEDS_CHECK to "Khoảng cách vượt phạm vi hệ chiếu cục bộ 50 km."
        }

        // Tolerance band check
        val tol = facility.toleranceM
        if (tol > 0.0 && abs(measurement.rawDistanceM - thresholdM) <= tol) {
            return ComplianceStatus.NEEDS_CHECK to
                "Số đo (${String.format("%.2f", measurement.rawDistanceM)} m) nằm trong dải sai số ±${tol} m quanh ngưỡng ${thresholdM.toInt()} m."
        }

        // Exact unrounded comparison
        return if (measurement.rawDistanceM < thresholdM) {
            ComplianceStatus.BELOW_THRESHOLD to
                "Dưới ngưỡng (${String.format("%.2f", measurement.rawDistanceM)} m < ${thresholdM.toInt()} m)."
        } else {
            ComplianceStatus.MEETS_THRESHOLD to
                "Đạt ngưỡng — Bằng hoặc trên ngưỡng (${String.format("%.2f", measurement.rawDistanceM)} m ≥ ${thresholdM.toInt()} m)."
        }
    }
}
