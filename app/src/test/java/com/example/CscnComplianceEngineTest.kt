package com.example

import com.example.domain.cscn.CscnComplianceEngine
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.model.ComplianceStatus
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnMeasuredShape
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FacilityScale
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.OwnershipStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CscnComplianceEngineTest {

    private val center = GeoPoint(10.7769, 106.7009)

    private fun makeSquareAt(centerPt: GeoPoint, halfSizeM: Double = 10.0): GeoGeometry.Polygon {
        val nw = GeodesicCalculator.destinationPoint(
            GeodesicCalculator.destinationPoint(centerPt, 0.0, halfSizeM),
            270.0,
            halfSizeM
        )
        val ne = GeodesicCalculator.destinationPoint(nw, 90.0, halfSizeM * 2)
        val se = GeodesicCalculator.destinationPoint(ne, 180.0, halfSizeM * 2)
        val sw = GeodesicCalculator.destinationPoint(se, 270.0, halfSizeM * 2)
        return GeoGeometry.Polygon(listOf(nw, ne, se, sw))
    }

    private fun sourceShape(): CscnMeasuredShape = CscnMeasuredShape(
        id = "src-1",
        roleLabel = "Chuồng nuôi chính",
        geometry = makeSquareAt(center, 10.0),
        sourceType = GeometrySourceType.FIELD_MEASURED,
        verificationDate = "2026-12-20",
        recordCode = "HS-01"
    )

    private fun targetAtEdgeDistance(
        edgeDistanceM: Double,
        category: CscnCategory,
        sourceType: GeometrySourceType = GeometrySourceType.FIELD_MEASURED,
        boundaryConfirmed: Boolean = true,
        waterConfirmed: Boolean = true,
        livestockActive: Boolean = true,
        ownership: OwnershipStatus = OwnershipStatus.DIFFERENT_OWNER,
        targetOwnerCode: String = "OWN-B",
        isPointOnly: Boolean = false
    ): CscnTargetDossier {
        // Source east edge is 10 m east of center; target west edge at 10 + edgeDistanceM -> target center at 20 + edgeDistanceM east
        val targetCenter = GeodesicCalculator.destinationPoint(center, 90.0, 20.0 + edgeDistanceM)
        val geom = if (isPointOnly) {
            GeoGeometry.Point(GeodesicCalculator.destinationPoint(center, 90.0, 10.0 + edgeDistanceM))
        } else {
            makeSquareAt(targetCenter, 10.0)
        }
        return CscnTargetDossier(
            featureId = "tgt-${category.key}",
            name = category.labelVi,
            category = category,
            isPointOnly = isPointOnly,
            shapes = listOf(
                CscnMeasuredShape(
                    id = "shp-1",
                    roleLabel = "Ranh giới",
                    geometry = geom,
                    sourceType = sourceType,
                    verificationDate = "2026-12-20",
                    recordCode = "HS-TGT"
                )
            ),
            sourceType = sourceType,
            verificationDate = "2026-12-20",
            recordCode = "HS-TGT",
            boundaryConfirmed = boundaryConfirmed,
            waterCommunityConfirmed = waterConfirmed,
            livestockActiveConfirmed = livestockActive,
            ownershipStatus = ownership,
            targetOwnerCode = targetOwnerCode
        )
    }

    @Test
    fun `exact 50m 400m 500m threshold checks without and with tolerance`() {
        val profileNoTol = CscnFacilityProfile(
            projectId = "p1",
            scale = FacilityScale.LARGE,
            ownerCode = "OWN-A",
            center = center,
            centerConfirmed = true,
            searchRadiusM = 1500,
            toleranceM = 0.0
        )

        // 50 m livestock
        val farm49 = targetAtEdgeDistance(49.5, CscnCategory.LIVESTOCK_FARM)
        assertEquals(ComplianceStatus.BELOW_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), farm49).complianceStatus)
        val farm50 = targetAtEdgeDistance(50.05, CscnCategory.LIVESTOCK_FARM)
        assertEquals(ComplianceStatus.MEETS_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), farm50).complianceStatus)

        // 400 m residential
        val res399 = targetAtEdgeDistance(399.5, CscnCategory.RESIDENTIAL_COMMUNITY)
        assertEquals(ComplianceStatus.BELOW_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), res399).complianceStatus)
        val res400 = targetAtEdgeDistance(400.1, CscnCategory.RESIDENTIAL_COMMUNITY)
        assertEquals(ComplianceStatus.MEETS_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), res400).complianceStatus)

        // 500 m school
        val sch499 = targetAtEdgeDistance(499.5, CscnCategory.SCHOOL)
        assertEquals(ComplianceStatus.BELOW_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), sch499).complianceStatus)
        val sch500 = targetAtEdgeDistance(500.1, CscnCategory.SCHOOL)
        assertEquals(ComplianceStatus.MEETS_THRESHOLD, CscnComplianceEngine.evaluateTarget(profileNoTol, listOf(sourceShape()), sch500).complianceStatus)

        // With tolerance band +-2m -> 500.1m falls within tolerance -> NEEDS_CHECK
        val profileWithTol = profileNoTol.copy(toleranceM = 2.0)
        assertEquals(ComplianceStatus.NEEDS_CHECK, CscnComplianceEngine.evaluateTarget(profileWithTol, listOf(sourceShape()), sch500).complianceStatus)
    }

    @Test
    fun `same owner and owner code contradiction rules for 50m livestock farm`() {
        val profile = CscnFacilityProfile(
            projectId = "p1",
            scale = FacilityScale.LARGE,
            ownerCode = "OWN-A",
            center = center,
            centerConfirmed = true
        )

        val sameOwner = targetAtEdgeDistance(
            20.0,
            CscnCategory.LIVESTOCK_FARM,
            ownership = OwnershipStatus.SAME_OWNER,
            targetOwnerCode = "OWN-A"
        )
        assertEquals(ComplianceStatus.NOT_APPLICABLE, CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), sameOwner).complianceStatus)

        // Contradiction: matching owner codes but marked DIFFERENT_OWNER -> NEEDS_CHECK
        val contradiction = targetAtEdgeDistance(
            80.0,
            CscnCategory.LIVESTOCK_FARM,
            ownership = OwnershipStatus.DIFFERENT_OWNER,
            targetOwnerCode = "OWN-A"
        )
        val evalContra = CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), contradiction)
        assertEquals(ComplianceStatus.NEEDS_CHECK, evalContra.complianceStatus)
        assertTrue(evalContra.statusDetailVi.contains("Mâu thuẫn mã chủ sở hữu"))

        // Missing owner verification -> NEEDS_CHECK
        val unverifiedOwner = targetAtEdgeDistance(
            80.0,
            CscnCategory.LIVESTOCK_FARM,
            ownership = OwnershipStatus.UNVERIFIED,
            targetOwnerCode = ""
        )
        assertEquals(ComplianceStatus.NEEDS_CHECK, CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), unverifiedOwner).complianceStatus)
    }

    @Test
    fun `point only, estimated boundary, and unconfirmed water source return NEEDS_CHECK`() {
        val profile = CscnFacilityProfile(projectId = "p1", scale = FacilityScale.LARGE, center = center, centerConfirmed = true)

        val pointOnly = targetAtEdgeDistance(600.0, CscnCategory.HOSPITAL, isPointOnly = true)
        val evalPt = CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), pointOnly)
        assertEquals(ComplianceStatus.NEEDS_CHECK, evalPt.complianceStatus)
        assertEquals("Ước tính từ tâm đến ghim", evalPt.measurement?.methodLabelVi)

        val estimated = targetAtEdgeDistance(600.0, CscnCategory.MARKET, sourceType = GeometrySourceType.PERMITTED_MAP_ESTIMATE)
        val evalEst = CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), estimated)
        assertEquals(ComplianceStatus.NEEDS_CHECK, evalEst.complianceStatus)
        assertEquals("Ước tính theo ranh giới", evalEst.measurement?.methodLabelVi)

        val unconfirmedWater = targetAtEdgeDistance(600.0, CscnCategory.COMMUNITY_WATER_SOURCE, waterConfirmed = false)
        assertEquals(ComplianceStatus.NEEDS_CHECK, CscnComplianceEngine.evaluateTarget(profile, listOf(sourceShape()), unconfirmedWater).complianceStatus)
    }

    @Test
    fun `search radius 1000m vs 1500m marks included targets outside shrunk radius`() {
        val targetAt1200 = targetAtEdgeDistance(1190.0, CscnCategory.SCHOOL)
        val profile1500 = CscnFacilityProfile(projectId = "p1", scale = FacilityScale.LARGE, center = center, searchRadiusM = 1500)
        val eval1500 = CscnComplianceEngine.evaluateTarget(profile1500, listOf(sourceShape()), targetAt1200)
        assertFalse(eval1500.outsideNewSearchRadius)

        val profile1000 = profile1500.copy(searchRadiusM = 1000)
        val eval1000 = CscnComplianceEngine.evaluateTarget(profile1000, listOf(sourceShape()), targetAt1200)
        assertTrue(eval1000.outsideNewSearchRadius)
    }
}
