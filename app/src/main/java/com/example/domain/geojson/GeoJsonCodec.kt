package com.example.domain.geojson

import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.model.DemoExpectedCheck
import com.example.domain.model.DemoMetadata
import com.example.domain.model.FeatureRole
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometryType
import com.example.domain.model.SurveyFeature
import com.example.domain.model.SurveyLayer
import com.example.domain.model.SurveyProject
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object GeoJsonCodec {
    const val MAX_GEOJSON_BYTES = 15L * 1024L * 1024L

    data class ParsedGeoJson(
        val features: List<SurveyFeature>,
        val layers: List<SurveyLayer>,
        val demoMetadata: DemoMetadata?,
        val warnings: List<String>,
        val errors: List<String>,
        val geometryCounts: Map<GeometryType, Int>
    )

    fun parseFeatureCollection(
        rawJson: String,
        projectId: String
    ): ParsedGeoJson {
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_GEOJSON_BYTES) {
            return ParsedGeoJson(
                features = emptyList(),
                layers = emptyList(),
                demoMetadata = null,
                warnings = emptyList(),
                errors = listOf("Tệp vượt quá giới hạn dung lượng 15 MB của ứng dụng."),
                geometryCounts = emptyMap()
            )
        }

        val root = runCatching { JSONObject(rawJson) }.getOrElse {
            return ParsedGeoJson(
                features = emptyList(),
                layers = emptyList(),
                demoMetadata = null,
                warnings = emptyList(),
                errors = listOf("Tệp không phải định dạng JSON hợp lệ: ${it.message ?: "lỗi cú pháp"}"),
                geometryCounts = emptyMap()
            )
        }

        if (root.optString("type") != "FeatureCollection") {
            return ParsedGeoJson(
                features = emptyList(),
                layers = emptyList(),
                demoMetadata = null,
                warnings = emptyList(),
                errors = listOf("Tài liệu GeoJSON phải có type = \"FeatureCollection\"."),
                geometryCounts = emptyMap()
            )
        }

        // Check optional legacy CRS member; reject non-WGS84 CRSs cleanly
        if (root.has("crs") && !root.isNull("crs")) {
            val crsObj = root.optJSONObject("crs")
            val crsName = crsObj?.optJSONObject("properties")?.optString("name") ?: ""
            val isWgs84 = crsName.isBlank() ||
                crsName.contains("4326", ignoreCase = true) ||
                crsName.contains("CRS84", ignoreCase = true) ||
                crsName.contains("WGS84", ignoreCase = true)
            if (!isWgs84) {
                return ParsedGeoJson(
                    features = emptyList(),
                    layers = emptyList(),
                    demoMetadata = null,
                    warnings = emptyList(),
                    errors = listOf("Hệ tọa độ '$crsName' không được hỗ trợ khi nhập GeoJSON. Chỉ hỗ trợ WGS84 (RFC 7946)."),
                    geometryCounts = emptyMap()
                )
            }
        }

        val demoMeta = parseDemoMetadata(root.optJSONObject("demoMetadata"))
        val featuresArr = root.optJSONArray("features")
            ?: return ParsedGeoJson(
                features = emptyList(),
                layers = emptyList(),
                demoMetadata = demoMeta,
                warnings = emptyList(),
                errors = listOf("Thiếu mảng \"features\" trong FeatureCollection."),
                geometryCounts = emptyMap()
            )

        val features = mutableListOf<SurveyFeature>()
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val layerIds = linkedSetOf<String>()
        val counts = mutableMapOf<GeometryType, Int>()

        for (i in 0 until featuresArr.length()) {
            val fObj = featuresArr.optJSONObject(i)
            if (fObj == null) {
                errors.add("Đối tượng thứ ${i + 1} không phải JSON object.")
                continue
            }
            val rawId = if (fObj.has("id") && !fObj.isNull("id")) fObj.opt("id")?.toString() else null
            val featureId = rawId?.takeIf { it.isNotBlank() } ?: "feat-${i + 1}-${UUID.randomUUID().toString().take(6)}"
            val propsObj = fObj.optJSONObject("properties") ?: JSONObject()
            val propsMap = jsonObjectToMap(propsObj)

            val layerId = propsObj.optString("layerId").takeIf { it.isNotBlank() } ?: "lop_mac_dinh"
            val name = propsObj.optString("name").takeIf { it.isNotBlank() }
                ?: propsObj.optString("ten").takeIf { it.isNotBlank() }
                ?: featureId
            val code = propsObj.optString("code").takeIf { it.isNotBlank() } ?: featureId
            val role = FeatureRole.fromKey(propsObj.optString("role").takeIf { it.isNotBlank() })
            val category = propsObj.optString("category").takeIf { it.isNotBlank() }
            val boundaryConfirmed = propsObj.optBoolean("boundaryConfirmed", false)
            val verificationSource = propsObj.optString("verificationSource").takeIf { it.isNotBlank() }
            val verificationDate = propsObj.optString("verificationDate").takeIf { it.isNotBlank() }
            val recordCode = propsObj.optString("recordCode").takeIf { it.isNotBlank() }
            val ownerId = propsObj.optString("ownerId").takeIf { it.isNotBlank() }
                ?: propsObj.optString("ownerCode").takeIf { it.isNotBlank() }
            val ownerStatus = propsObj.optString("ownerStatus").takeIf { it.isNotBlank() }
            val notes = propsObj.optString("notes").takeIf { it.isNotBlank() }

            val geomObj = fObj.optJSONObject("geometry")
            if (geomObj == null) {
                errors.add("Đối tượng '$name' ($featureId) thiếu geometry.")
                continue
            }
            val parsedGeom = parseGeometry(geomObj)
            if (parsedGeom.isFailure) {
                errors.add("Đối tượng '$name': ${parsedGeom.exceptionOrNull()?.message}")
                continue
            }
            val geom = parsedGeom.getOrThrow()
            val validation = JtsGeometryEngine.validateAndMeasure(geom)
            if (!validation.isValid) {
                errors.add("Đối tượng '$name': ${validation.errors.joinToString("; ")}")
                continue
            }
            warnings.addAll(validation.warnings.map { "Đối tượng '$name': $it" })

            layerIds.add(layerId)
            counts[geom.type] = (counts[geom.type] ?: 0) + 1
            features.add(
                SurveyFeature(
                    id = featureId,
                    projectId = projectId,
                    layerId = layerId,
                    featureCode = code,
                    name = name,
                    role = role,
                    category = category,
                    geometry = geom,
                    properties = propsMap,
                    boundaryConfirmed = boundaryConfirmed,
                    verificationSource = verificationSource,
                    verificationDate = verificationDate,
                    recordCode = recordCode,
                    ownerId = ownerId,
                    ownerStatus = ownerStatus,
                    notes = notes,
                    statusLabel = if (boundaryConfirmed) "Đã xác nhận" else "Đã lưu"
                )
            )
        }

        val palette = listOf("#0F5C54", "#B86B11", "#2B5C78", "#2E7D32", "#8E24AA", "#D84315")
        val layers = layerIds.mapIndexed { idx, lid ->
            SurveyLayer(
                id = "${projectId}_$lid",
                projectId = projectId,
                layerId = lid,
                name = prettifyLayerName(lid),
                colorHex = palette[idx % palette.size],
                visible = true,
                displayOrder = idx
            )
        }

        return ParsedGeoJson(
            features = features,
            layers = layers,
            demoMetadata = demoMeta,
            warnings = warnings.distinct(),
            errors = errors,
            geometryCounts = counts
        )
    }

    fun exportFeatureCollection(
        project: SurveyProject,
        features: List<SurveyFeature>
    ): String {
        val root = JSONObject()
        root.put("type", "FeatureCollection")
        root.put("name", project.name)

        // Preserve demoMetadata if present
        project.demoMetadata?.rawJson?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()?.let { root.put("demoMetadata", it) }
        }

        val arr = JSONArray()
        for (f in features) {
            val fObj = JSONObject()
            fObj.put("type", "Feature")
            fObj.put("id", f.id)

            val props = JSONObject()
            f.properties.forEach { (k, v) ->
                if (v != null) props.put(k, v)
            }
            props.put("layerId", f.layerId)
            props.put("name", f.name)
            if (f.featureCode.isNotBlank()) props.put("code", f.featureCode)
            if (f.role != FeatureRole.NONE) props.put("role", f.role.key)
            f.category?.let { props.put("category", it) }
            if (f.boundaryConfirmed) props.put("boundaryConfirmed", true)
            f.verificationSource?.let { props.put("verificationSource", it) }
            f.verificationDate?.let { props.put("verificationDate", it) }
            f.recordCode?.let { props.put("recordCode", it) }
            f.ownerId?.let { props.put("ownerId", it) }
            f.ownerStatus?.let { props.put("ownerStatus", it) }
            f.notes?.let { props.put("notes", it) }

            fObj.put("properties", props)
            fObj.put("geometry", geometryToJson(f.geometry))
            arr.put(fObj)
        }
        root.put("features", arr)
        return root.toString(2)
    }

    fun geometryToJson(geometry: GeoGeometry): JSONObject {
        val obj = JSONObject()
        obj.put("type", geometry.type.geoJsonName)
        when (geometry) {
            is GeoGeometry.Point -> {
                obj.put("coordinates", coordToJson(geometry.point))
            }
            is GeoGeometry.LineString -> {
                obj.put("coordinates", ringToJson(geometry.points))
            }
            is GeoGeometry.Polygon -> {
                val rings = JSONArray()
                rings.put(ringToJson(JtsGeometryEngine.ensureClosedRing(geometry.exterior)))
                geometry.holes.forEach { hole ->
                    rings.put(ringToJson(JtsGeometryEngine.ensureClosedRing(hole)))
                }
                obj.put("coordinates", rings)
            }
            is GeoGeometry.MultiPoint -> {
                val arr = JSONArray()
                geometry.points.forEach { arr.put(coordToJson(it)) }
                obj.put("coordinates", arr)
            }
            is GeoGeometry.MultiLineString -> {
                val arr = JSONArray()
                geometry.lines.forEach { arr.put(ringToJson(it)) }
                obj.put("coordinates", arr)
            }
            is GeoGeometry.MultiPolygon -> {
                val polys = JSONArray()
                geometry.polygons.forEach { poly ->
                    val rings = JSONArray()
                    rings.put(ringToJson(JtsGeometryEngine.ensureClosedRing(poly.exterior)))
                    poly.holes.forEach { hole ->
                        rings.put(ringToJson(JtsGeometryEngine.ensureClosedRing(hole)))
                    }
                    polys.put(rings)
                }
                obj.put("coordinates", polys)
            }
        }
        return obj
    }

    fun parseGeometry(obj: JSONObject): Result<GeoGeometry> = runCatching {
        val typeName = obj.optString("type")
        val type = GeometryType.fromGeoJsonName(typeName)
            ?: error("Loại hình học '$typeName' không được hỗ trợ.")
        val coords = obj.optJSONArray("coordinates")
            ?: error("Thiếu trường 'coordinates'.")

        when (type) {
            GeometryType.POINT -> GeoGeometry.Point(parseCoord(coords))
            GeometryType.LINE_STRING -> GeoGeometry.LineString(parseCoordList(coords))
            GeometryType.POLYGON -> parsePolygonCoords(coords)
            GeometryType.MULTI_POINT -> GeoGeometry.MultiPoint(parseCoordList(coords))
            GeometryType.MULTI_LINE_STRING -> {
                val lines = (0 until coords.length()).map { idx ->
                    parseCoordList(coords.getJSONArray(idx))
                }
                GeoGeometry.MultiLineString(lines)
            }
            GeometryType.MULTI_POLYGON -> {
                val polys = (0 until coords.length()).map { idx ->
                    parsePolygonCoords(coords.getJSONArray(idx))
                }
                GeoGeometry.MultiPolygon(polys)
            }
        }
    }

    private fun parsePolygonCoords(ringsArr: JSONArray): GeoGeometry.Polygon {
        require(ringsArr.length() >= 1) { "Polygon phải có ít nhất 1 vòng ngoài." }
        val exterior = parseCoordList(ringsArr.getJSONArray(0))
        val holes = (1 until ringsArr.length()).map { idx ->
            parseCoordList(ringsArr.getJSONArray(idx))
        }
        return GeoGeometry.Polygon(exterior, holes)
    }

    private fun parseCoordList(arr: JSONArray): List<GeoPoint> {
        return (0 until arr.length()).map { idx ->
            parseCoord(arr.getJSONArray(idx))
        }
    }

    /**
     * RFC 7946 order: [longitude, latitude(, elevation)]
     */
    private fun parseCoord(arr: JSONArray): GeoPoint {
        require(arr.length() >= 2) { "Tọa độ phải có ít nhất 2 phần tử [kinh độ, vĩ độ]." }
        val lng = arr.getDouble(0)
        val lat = arr.getDouble(1)
        val pt = GeoPoint(lat = lat, lng = lng)
        require(pt.isValidWgs84()) { "Tọa độ [lng=$lng, lat=$lat] nằm ngoài phạm vi WGS84." }
        return pt
    }

    private fun coordToJson(pt: GeoPoint): JSONArray = JSONArray().apply {
        put(pt.lng)
        put(pt.lat)
    }

    private fun ringToJson(pts: List<GeoPoint>): JSONArray = JSONArray().apply {
        pts.forEach { put(coordToJson(it)) }
    }

    private fun parseDemoMetadata(obj: JSONObject?): DemoMetadata? {
        if (obj == null) return null
        val thresholds = mutableMapOf<String, Double>()
        obj.optJSONObject("thresholdsM")?.let { tObj ->
            val keys = tObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = tObj.optDouble(k, Double.NaN)
                if (!v.isNaN()) thresholds[k] = v
            }
        }
        val selRadius = obj.optJSONObject("selection")?.optDouble("radiusM", Double.NaN)
            ?.takeIf { !it.isNaN() }

        val siteObj = obj.optJSONObject("sampleSite")
        val siteCenter = siteObj?.let { s ->
            val lat = s.optDouble("lat", Double.NaN)
            val lng = s.optDouble("lng", Double.NaN)
            if (!lat.isNaN() && !lng.isNaN()) GeoPoint(lat, lng) else null
        }

        val searchSets = mutableMapOf<Int, List<String>>()
        obj.optJSONObject("surroundings")?.optJSONObject("expectedSearchSets")?.let { setsObj ->
            val keys = setsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val radiusKey = k.toIntOrNull()
                val arr = setsObj.optJSONArray(k)
                if (radiusKey != null && arr != null) {
                    searchSets[radiusKey] = (0 until arr.length()).map { arr.optString(it) }
                }
            }
        }

        val expectedChecks = mutableListOf<DemoExpectedCheck>()
        obj.optJSONArray("expectedChecks")?.let { chkArr ->
            for (i in 0 until chkArr.length()) {
                val item = chkArr.optJSONObject(i) ?: continue
                val fId = item.optString("featureId")
                if (fId.isNotBlank()) {
                    expectedChecks.add(
                        DemoExpectedCheck(
                            featureId = fId,
                            expectedDistanceM = item.optDouble("expectedDistanceM", Double.NaN).takeIf { !it.isNaN() },
                            toleranceM = item.optDouble("toleranceM", Double.NaN).takeIf { !it.isNaN() },
                            expectedStatus = item.optString("expectedStatus").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }

        return DemoMetadata(
            thresholdsM = thresholds,
            selectionRadiusM = selRadius,
            sampleSiteName = siteObj?.optString("name")?.takeIf { it.isNotBlank() },
            sampleSiteAddress = siteObj?.optString("address")?.takeIf { it.isNotBlank() },
            sampleSiteScale = siteObj?.optString("scale")?.takeIf { it.isNotBlank() },
            sampleSiteOwnerCode = siteObj?.optString("ownerCode")?.takeIf { it.isNotBlank() },
            sampleSiteCenter = siteCenter,
            expectedSearchSets = searchSets,
            expectedChecks = expectedChecks,
            rawJson = obj.toString()
        )
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            map[k] = when (v) {
                JSONObject.NULL -> null
                is JSONObject -> jsonObjectToMap(v)
                is JSONArray -> (0 until v.length()).map { v.opt(it) }
                else -> v
            }
        }
        return map
    }

    private fun prettifyLayerName(layerId: String): String = when (layerId) {
        "lop_mac_dinh" -> "Lớp khảo sát mặc định"
        "tuyen_khao_sat" -> "Tuyến khảo sát GPS"
        else -> layerId.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
    }
}
