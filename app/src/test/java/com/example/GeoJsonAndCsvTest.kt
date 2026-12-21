package com.example

import com.example.data.remote.PlacesSearchService
import com.example.domain.cscn.CsvExporter
import com.example.domain.geo.Vn2000Transform
import com.example.domain.geojson.GeoJsonCodec
import com.example.domain.model.BursaWolfParams
import com.example.domain.model.ComplianceStatus
import com.example.domain.model.ControlPointCheck
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnDistanceMeasurement
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FacilityScale
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.GeometryType
import com.example.domain.model.PlacesCandidate
import com.example.domain.model.SurveyProject
import com.example.domain.model.Vn2000Configuration
import com.example.domain.model.Vn2000ConversionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeoJsonAndCsvTest {

    @Test
    fun `geojson preserves RFC 7946 lng-lat order, Vietnamese Unicode, Multi geometries, and demoMetadata`() {
        val sampleJson = """
        {
          "type": "FeatureCollection",
          "demoMetadata": {
            "thresholdsM": { "truong_hoc": 500 },
            "selection": { "radiusM": 1500 },
            "sampleSite": {
              "name": "Trang trại Bình Chánh",
              "scale": "large",
              "lat": 10.75,
              "lng": 106.60
            },
            "surroundings": {
              "expectedSearchSets": { "1000": ["f1"], "1500": ["f1", "f2"] }
            },
            "expectedChecks": [
              { "featureId": "f1", "expectedDistanceM": 420.0, "toleranceM": 5.0, "expectedStatus": "Dưới ngưỡng" }
            ]
          },
          "features": [
            {
              "type": "Feature",
              "id": "f1",
              "properties": {
                "layerId": "truong_hoc",
                "name": "Trường Tiểu học Hòa Bình",
                "role": "target",
                "category": "truong_hoc",
                "boundaryConfirmed": true
              },
              "geometry": {
                "type": "MultiPolygon",
                "coordinates": [[[[106.605, 10.752], [106.606, 10.752], [106.606, 10.753], [106.605, 10.753], [106.605, 10.752]]]]
              }
            }
          ]
        }
        """.trimIndent()

        val parsed = GeoJsonCodec.parseFeatureCollection(sampleJson, "proj-1")
        assertTrue(parsed.errors.isEmpty())
        assertEquals(1, parsed.features.size)
        val feat = parsed.features.first()
        assertEquals("f1", feat.id)
        assertEquals("Trường Tiểu học Hòa Bình", feat.name)
        assertEquals(GeometryType.MULTI_POLYGON, feat.geometry.type)
        val pt = feat.geometry.allPoints().first()
        assertEquals(10.752, pt.lat, 1e-6)
        assertEquals(106.605, pt.lng, 1e-6)

        assertNotNull(parsed.demoMetadata)
        assertEquals(500.0, parsed.demoMetadata!!.thresholdsM["truong_hoc"]!!, 0.01)
        assertEquals(listOf("f1", "f2"), parsed.demoMetadata!!.expectedSearchSets[1500])

        val exported = GeoJsonCodec.exportFeatureCollection(
            SurveyProject(id = "proj-1", name = "Mẫu", description = "", isSample = true, demoMetadata = parsed.demoMetadata),
            parsed.features
        )
        val reParsed = GeoJsonCodec.parseFeatureCollection(exported, "proj-2")
        assertEquals(1, reParsed.features.size)
        assertEquals(GeometryType.MULTI_POLYGON, reParsed.features.first().geometry.type)
    }

    @Test
    fun `geojson rejects non-WGS84 CRS cleanly`() {
        val badCrs = """
        {
          "type": "FeatureCollection",
          "crs": { "type": "name", "properties": { "name": "EPSG:3405" } },
          "features": []
        }
        """.trimIndent()
        val parsed = GeoJsonCodec.parseFeatureCollection(badCrs, "p1")
        assertTrue(parsed.errors.isNotEmpty())
    }

    @Test
    fun `csv export includes UTF8 BOM, Vietnamese headers, sample notice, and formula injection defense`() {
        val profile = CscnFacilityProfile(
            projectId = "p1",
            facilityName = "=SUM(A1:A2)",
            address = "Ấp 3, Bình Chánh, TP.HCM",
            scale = FacilityScale.LARGE,
            center = GeoPoint(10.75, 106.60)
        )
        val target = CscnTargetDossier(
            featureId = "t1",
            name = "+Trường \"Mẫu\", Quận 1",
            address = "Số 1, Đường A",
            category = CscnCategory.SCHOOL,
            isPointOnly = false,
            shapes = emptyList(),
            sourceType = GeometrySourceType.FIELD_MEASURED,
            verificationDate = "2026-12-20",
            recordCode = "HS-01",
            boundaryConfirmed = true,
            measurement = CscnDistanceMeasurement(
                sourceGeomId = "s1",
                targetGeomId = "t1",
                rawDistanceM = 512.34,
                endpoint1 = GeoPoint(10.75, 106.60),
                endpoint2 = GeoPoint(10.754, 106.60),
                methodLabelVi = "Đo mép gần nhất",
                timestampMs = 1000L
            ),
            thresholdM = 500.0,
            complianceStatus = ComplianceStatus.MEETS_THRESHOLD
        )

        val csv = CsvExporter.exportCscnResults(profile, listOf(target), isSampleProject = true)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("DỮ LIỆU GIẢ LẬP"))
        assertTrue(csv.contains("QLCN-CCCNTYTPHCM"))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("\"'+Trường \"\"Mẫu\"\", Quận 1\""))
    }

    @Test
    fun `vn2000 remains locked until verified with independent control point`() {
        val unverified = Vn2000Configuration()
        val res1 = Vn2000Transform.convertWgs84ToVn2000(GeoPoint(10.7769, 106.7009), unverified)
        assertTrue(res1 is Vn2000ConversionResult.Unverified)

        val cfg = Vn2000Configuration(
            crsNameOrEpsg = "VN-2000 / TM-3 TP.HCM",
            zoneTypeDeg = 3,
            centralMeridianDeg = 105.75,
            scaleFactor = 0.9999,
            datumParams = BursaWolfParams(dxMeters = -191.90441429, dyMeters = -39.30318279, dzMeters = -111.45032835)
        )
        val rawExpected = Vn2000Transform.projectRaw(GeoPoint(10.7769, 106.7009), cfg)
        val cpPass = Vn2000Transform.evaluateControlPoint(
            cfg,
            ControlPointCheck(
                label = "Mốc đối chứng",
                wgs84Lat = 10.7769,
                wgs84Lng = 106.7009,
                expectedEastingM = rawExpected.first,
                expectedNorthingM = rawExpected.second,
                maxToleranceM = 0.5
            )
        )
        assertTrue(cpPass.passed)
        val verifiedCfg = cfg.copy(controlPoint = cpPass)
        val res2 = Vn2000Transform.convertWgs84ToVn2000(GeoPoint(10.7769, 106.7009), verifiedCfg)
        assertTrue(res2 is Vn2000ConversionResult.Verified)

        val cpFail = Vn2000Transform.evaluateControlPoint(
            cfg,
            ControlPointCheck(
                label = "Mốc sai",
                wgs84Lat = 10.7769,
                wgs84Lng = 106.7009,
                expectedEastingM = rawExpected.first + 50.0,
                expectedNorthingM = rawExpected.second,
                maxToleranceM = 0.5
            )
        )
        assertFalse(cpFail.passed)
    }

    @Test
    fun `places candidates deduplicate by Place ID`() {
        val c1 = PlacesCandidate("pid-1", "Trường A", listOf("school"), "Địa chỉ A", GeoPoint(10.77, 106.70), 300.0, "Nearby Search")
        val c2 = PlacesCandidate("pid-1", "Trường A", listOf("school"), "Địa chỉ A", GeoPoint(10.77, 106.70), 305.0, "Text Search (trường học)")
        val c3 = PlacesCandidate("pid-2", "Chợ B", listOf("market"), null, GeoPoint(10.78, 106.71), 500.0, "Nearby Search")
        val deduped = PlacesSearchService.deduplicatePlaces(listOf(c1, c2, c3))
        assertEquals(2, deduped.size)
        assertEquals("pid-1", deduped[0].placeId)
        assertTrue(deduped[0].querySource.contains("Nearby Search"))
        assertTrue(deduped[0].querySource.contains("Text Search"))
    }
}
