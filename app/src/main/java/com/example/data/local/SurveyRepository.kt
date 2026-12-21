package com.example.data.local

import android.content.Context
import com.example.domain.geojson.GeoJsonCodec
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnMeasuredShape
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.DemoExpectedCheck
import com.example.domain.model.DemoMetadata
import com.example.domain.model.FacilityScale
import com.example.domain.model.FeatureRole
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.OwnershipStatus
import com.example.domain.model.SurveyFeature
import com.example.domain.model.SurveyLayer
import com.example.domain.model.SurveyProject
import com.example.domain.model.TrackRecordingState
import com.example.domain.model.TrackSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SurveyRepository(
    private val context: Context,
    private val dao: SurveyDao,
    val preferences: AppPreferences
) {
    companion object {
        const val SAMPLE_ASSET_FILENAME = "du_lieu_mau_gis_tphcm.geojson"
    }

    val projects: Flow<List<SurveyProject>> = dao.observeProjects().map { list ->
        list.map { it.toDomain() }
    }

    fun observeProject(projectId: String): Flow<SurveyProject?> =
        dao.observeProject(projectId).map { it?.toDomain() }

    fun observeLayers(projectId: String): Flow<List<SurveyLayer>> =
        dao.observeLayers(projectId).map { list -> list.map { it.toDomain() } }

    fun observeFeatures(projectId: String): Flow<List<SurveyFeature>> =
        dao.observeFeatures(projectId).map { list -> list.mapNotNull { it.toDomainOrNull() } }

    fun observeCscnProfile(projectId: String): Flow<CscnFacilityProfile?> =
        dao.observeCscnProfile(projectId).map { it?.toDomain() }

    fun observeCscnSourceShapes(projectId: String): Flow<List<CscnMeasuredShape>> =
        dao.observeCscnSourceShapes(projectId).map { list -> list.mapNotNull { it.toDomainOrNull() } }

    fun observeCscnTargetStates(projectId: String): Flow<List<CscnTargetStateEntity>> =
        dao.observeCscnTargetStates(projectId)

    fun observeActiveTrackSession(projectId: String): Flow<TrackSessionEntity?> =
        dao.observeActiveTrackSession(projectId)

    fun observeTrackSamples(sessionId: String): Flow<List<TrackSample>> =
        dao.observeTrackSamples(sessionId).map { list ->
            list.map {
                TrackSample(
                    point = GeoPoint(it.lat, it.lng),
                    accuracyMeters = it.accuracyMeters,
                    timestampMs = it.timestampMs,
                    segmentIndex = it.segmentIndex
                )
            }
        }

    fun readBundledSampleGeoJsonOrNull(): String? {
        return runCatching {
            context.assets.open(SAMPLE_ASSET_FILENAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    suspend fun getExistingSampleProjects(): List<SurveyProject> =
        dao.getSampleProjects().map { it.toDomain() }

    suspend fun ensureInitialProjectExists(): String {
        val existing = dao.getProjectById("du_an_mac_dinh")
        if (existing != null) return existing.id
        val now = System.currentTimeMillis()
        val defaultProj = SurveyProjectEntity(
            id = "du_an_mac_dinh",
            name = "Dự án khảo sát thực địa",
            description = "Dự án mặc định lưu trữ cục bộ trên thiết bị",
            isSample = false,
            sampleSignature = null,
            demoMetadataJson = null,
            createdAt = now,
            updatedAt = now
        )
        val defaultLayer = SurveyLayerEntity(
            id = "du_an_mac_dinh_lop_mac_dinh",
            projectId = "du_an_mac_dinh",
            layerId = "lop_mac_dinh",
            name = "Lớp khảo sát mặc định",
            colorHex = "#0F5C54",
            visible = true,
            displayOrder = 0
        )
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val profile = CscnProfileEntity(
            projectId = "du_an_mac_dinh",
            facilityName = "",
            address = "",
            scaleKey = FacilityScale.LARGE.key,
            applyLargeScaleRulesWhenOther = false,
            ownerCode = "",
            surveyDate = today,
            centerLat = null,
            centerLng = null,
            centerConfirmed = false,
            searchRadiusM = 1500,
            toleranceM = 0.0,
            fieldIsolationNotes = "",
            updatedAt = now
        )
        dao.saveProjectBundle(defaultProj, listOf(defaultLayer), emptyList(), profile)
        preferences.setActiveProjectId(defaultProj.id)
        return defaultProj.id
    }

    suspend fun createBlankProject(name: String, description: String): String {
        val id = "proj_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val proj = SurveyProjectEntity(
            id = id,
            name = name.trim().ifEmpty { "Dự án mới" },
            description = description.trim(),
            isSample = false,
            sampleSignature = null,
            demoMetadataJson = null,
            createdAt = now,
            updatedAt = now
        )
        val layer = SurveyLayerEntity(
            id = "${id}_lop_mac_dinh",
            projectId = id,
            layerId = "lop_mac_dinh",
            name = "Lớp khảo sát mặc định",
            colorHex = "#0F5C54",
            visible = true,
            displayOrder = 0
        )
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val profile = CscnProfileEntity(
            projectId = id,
            facilityName = "",
            address = "",
            scaleKey = FacilityScale.LARGE.key,
            applyLargeScaleRulesWhenOther = false,
            ownerCode = "",
            surveyDate = today,
            centerLat = null,
            centerLng = null,
            centerConfirmed = false,
            searchRadiusM = 1500,
            toleranceM = 0.0,
            fieldIsolationNotes = "",
            updatedAt = now
        )
        dao.saveProjectBundle(proj, listOf(layer), emptyList(), profile)
        preferences.setActiveProjectId(id)
        return id
    }

    suspend fun createSampleProjectFromGeoJson(
        rawJson: String,
        projectName: String = "Dữ liệu mẫu · TP.HCM"
    ): Result<String> = runCatching {
        val projectId = "sample_${UUID.randomUUID().toString().take(8)}"
        val parsed = GeoJsonCodec.parseFeatureCollection(rawJson, projectId)
        require(parsed.errors.isEmpty() || parsed.features.isNotEmpty()) {
            parsed.errors.joinToString("\n")
        }
        val now = System.currentTimeMillis()
        val signature = sha256(rawJson)
        val meta = parsed.demoMetadata
        val proj = SurveyProjectEntity(
            id = projectId,
            name = projectName,
            description = "Dự án dữ liệu mẫu (giả lập)",
            isSample = true,
            sampleSignature = signature,
            demoMetadataJson = meta?.rawJson,
            createdAt = now,
            updatedAt = now
        )
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        val profile = CscnProfileEntity(
            projectId = projectId,
            facilityName = meta?.sampleSiteName ?: "Cơ sở chăn nuôi mẫu",
            address = meta?.sampleSiteAddress ?: "",
            scaleKey = FacilityScale.fromKey(meta?.sampleSiteScale).key,
            applyLargeScaleRulesWhenOther = false,
            ownerCode = meta?.sampleSiteOwnerCode ?: "",
            surveyDate = today,
            centerLat = meta?.sampleSiteCenter?.lat,
            centerLng = meta?.sampleSiteCenter?.lng,
            centerConfirmed = meta?.sampleSiteCenter != null,
            searchRadiusM = meta?.selectionRadiusM?.toInt() ?: 1500,
            toleranceM = 0.0,
            fieldIsolationNotes = "",
            updatedAt = now
        )
        val layerEntities = parsed.layers.map { it.toEntity() }
        val featureEntities = parsed.features.map { it.toEntity() }
        dao.saveProjectBundle(proj, layerEntities, featureEntities, profile)

        // Seed source shapes if features have role == SOURCE
        parsed.features.filter { it.role == FeatureRole.SOURCE }.forEach { src ->
            dao.upsertCscnSourceShape(
                CscnSourceShapeEntity(
                    id = src.id,
                    projectId = projectId,
                    roleLabel = src.name,
                    geometryJson = GeoJsonCodec.geometryToJson(src.geometry).toString(),
                    sourceTypeKey = GeometrySourceType.fromKey(src.verificationSource).key,
                    verificationDate = src.verificationDate ?: today,
                    recordCode = src.recordCode ?: src.featureCode,
                    createdAt = now
                )
            )
        }

        preferences.setActiveProjectId(projectId)
        projectId
    }

    suspend fun importParsedGeoJsonIntoProject(
        projectId: String,
        parsed: GeoJsonCodec.ParsedGeoJson
    ) {
        val now = System.currentTimeMillis()
        val existingLayers = dao.getLayersSync(projectId).associateBy { it.layerId }
        val newLayers = parsed.layers.filter { it.layerId !in existingLayers }.map { it.toEntity() }
        val newFeatures = parsed.features.map { it.copy(projectId = projectId).toEntity() }
        dao.importIntoProject(projectId, newLayers, newFeatures, now)
    }

    suspend fun saveFeature(feature: SurveyFeature) {
        val existingLayers = dao.getLayersSync(feature.projectId)
        if (existingLayers.none { it.layerId == feature.layerId }) {
            dao.upsertLayers(
                listOf(
                    SurveyLayerEntity(
                        id = "${feature.projectId}_${feature.layerId}",
                        projectId = feature.projectId,
                        layerId = feature.layerId,
                        name = if (feature.layerId == "tuyen_khao_sat") "Tuyến khảo sát GPS" else feature.layerId,
                        colorHex = if (feature.layerId == "tuyen_khao_sat") "#1E6B9E" else "#0F5C54",
                        visible = true,
                        displayOrder = existingLayers.size
                    )
                )
            )
        }
        dao.upsertFeature(feature.toEntity())
        dao.touchProject(feature.projectId, System.currentTimeMillis())
    }

    suspend fun deleteFeature(projectId: String, featureId: String) {
        dao.deleteFeature(projectId, featureId)
        dao.touchProject(projectId, System.currentTimeMillis())
    }

    suspend fun toggleLayerVisibility(layerRowId: String, visible: Boolean) {
        dao.setLayerVisibility(layerRowId, visible)
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProjectById(projectId)
    }

    suspend fun exportProjectGeoJson(projectId: String): String? {
        val proj = dao.getProjectById(projectId)?.toDomain() ?: return null
        val features = dao.getFeaturesSync(projectId).mapNotNull { it.toDomainOrNull() }
        return GeoJsonCodec.exportFeatureCollection(proj, features)
    }

    // Track recording lifecycle
    suspend fun startTrackSession(projectId: String, name: String): TrackSessionEntity {
        val now = System.currentTimeMillis()
        val session = TrackSessionEntity(
            id = "trk_${UUID.randomUUID().toString().take(8)}",
            projectId = projectId,
            name = name,
            state = TrackRecordingState.RECORDING.name,
            currentSegmentIndex = 0,
            startedAt = now,
            updatedAt = now
        )
        dao.upsertTrackSession(session)
        return session
    }

    suspend fun pauseTrackSession(session: TrackSessionEntity) {
        if (session.state == TrackRecordingState.PAUSED.name) return
        dao.upsertTrackSession(
            session.copy(
                state = TrackRecordingState.PAUSED.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun resumeTrackSession(session: TrackSessionEntity) {
        val samples = dao.getTrackSamplesSync(session.id)
        val nextSegment = if (samples.any { it.segmentIndex == session.currentSegmentIndex }) {
            session.currentSegmentIndex + 1
        } else {
            session.currentSegmentIndex
        }
        dao.upsertTrackSession(
            session.copy(
                state = TrackRecordingState.RECORDING.name,
                currentSegmentIndex = nextSegment,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun appendTrackSample(sessionId: String, segmentIndex: Int, sample: TrackSample) {
        dao.insertTrackSample(
            TrackSampleEntity(
                sessionId = sessionId,
                segmentIndex = segmentIndex,
                lat = sample.point.lat,
                lng = sample.point.lng,
                accuracyMeters = sample.accuracyMeters,
                timestampMs = sample.timestampMs
            )
        )
    }

    suspend fun finishTrackSession(session: TrackSessionEntity): SurveyFeature? {
        val samples = dao.getTrackSamplesSync(session.id)
        val segments = samples.groupBy { it.segmentIndex }
            .toSortedMap()
            .values
            .map { seg -> seg.map { GeoPoint(it.lat, it.lng) } }
            .filter { it.size >= 2 }

        dao.deleteTrackSession(session.id)
        if (segments.isEmpty()) return null

        val geometry: GeoGeometry = if (segments.size == 1) {
            GeoGeometry.LineString(segments.first())
        } else {
            GeoGeometry.MultiLineString(segments)
        }
        val samplePayload = samples.map { s ->
            mapOf(
                "segmentIndex" to s.segmentIndex,
                "lat" to s.lat,
                "lng" to s.lng,
                "accuracyM" to s.accuracyMeters,
                "timestampMs" to s.timestampMs
            )
        }
        val feat = SurveyFeature(
            id = session.id,
            projectId = session.projectId,
            layerId = "tuyen_khao_sat",
            featureCode = session.id.uppercase(Locale.US),
            name = session.name,
            role = FeatureRole.REFERENCE,
            category = null,
            geometry = geometry,
            properties = mapOf(
                "segmentCount" to segments.size,
                "sampleCount" to samples.size,
                "trackSamples" to samplePayload
            ),
            statusLabel = "Đã ghi (${segments.size} đoạn)"
        )
        saveFeature(feat)
        return feat
    }

    // CSCN persistence
    suspend fun saveCscnProfile(profile: CscnFacilityProfile) {
        dao.upsertCscnProfile(
            CscnProfileEntity(
                projectId = profile.projectId,
                facilityName = profile.facilityName,
                address = profile.address,
                scaleKey = profile.scale.key,
                applyLargeScaleRulesWhenOther = profile.applyLargeScaleRulesWhenOther,
                ownerCode = profile.ownerCode,
                surveyDate = profile.surveyDate,
                centerLat = profile.center?.lat,
                centerLng = profile.center?.lng,
                centerConfirmed = profile.centerConfirmed,
                searchRadiusM = profile.searchRadiusM,
                toleranceM = profile.toleranceM,
                fieldIsolationNotes = profile.fieldIsolationNotes,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveCscnSourceShape(projectId: String, shape: CscnMeasuredShape) {
        dao.upsertCscnSourceShape(
            CscnSourceShapeEntity(
                id = shape.id,
                projectId = projectId,
                roleLabel = shape.roleLabel,
                geometryJson = GeoJsonCodec.geometryToJson(shape.geometry).toString(),
                sourceTypeKey = shape.sourceType.key,
                verificationDate = shape.verificationDate,
                recordCode = shape.recordCode,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCscnSourceShape(shapeId: String) {
        dao.deleteCscnSourceShape(shapeId)
    }

    suspend fun saveCscnTargetDossier(projectId: String, dossier: CscnTargetDossier) {
        val shapesArr = JSONArray()
        dossier.shapes.forEach { s ->
            shapesArr.put(JSONObject().apply {
                put("id", s.id)
                put("roleLabel", s.roleLabel)
                put("geometry", GeoJsonCodec.geometryToJson(s.geometry))
                put("sourceTypeKey", s.sourceType.key)
                put("verificationDate", s.verificationDate)
                put("recordCode", s.recordCode)
            })
        }
        dao.upsertCscnTargetState(
            CscnTargetStateEntity(
                rowId = "${projectId}::${dossier.featureId}",
                projectId = projectId,
                featureId = dossier.featureId,
                categoryKey = dossier.category.key,
                address = dossier.address,
                shapesJson = shapesArr.toString(),
                sourceTypeKey = dossier.sourceType.key,
                verificationDate = dossier.verificationDate,
                recordCode = dossier.recordCode,
                boundaryConfirmed = dossier.boundaryConfirmed,
                waterCommunityConfirmed = dossier.waterCommunityConfirmed,
                livestockActiveConfirmed = dossier.livestockActiveConfirmed,
                ownershipStatusKey = dossier.ownershipStatus.key,
                targetOwnerCode = dossier.targetOwnerCode,
                fieldNotes = dossier.fieldNotes,
                includedInDossier = dossier.includedInDossier,
                linkedPlaceId = dossier.linkedPlaceId,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

// Mapping helpers
private fun SurveyProjectEntity.toDomain(): SurveyProject {
    val meta = demoMetadataJson?.let { raw ->
        runCatching {
            val obj = JSONObject(raw)
            val thresholds = mutableMapOf<String, Double>()
            obj.optJSONObject("thresholdsM")?.let { t ->
                val keys = t.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = t.optDouble(k, Double.NaN)
                    if (!v.isNaN()) thresholds[k] = v
                }
            }
            val selRadius = obj.optJSONObject("selection")?.optDouble("radiusM", Double.NaN)?.takeIf { !it.isNaN() }
            val siteObj = obj.optJSONObject("sampleSite")
            val siteCenter = siteObj?.let { s ->
                val lat = s.optDouble("lat", Double.NaN)
                val lng = s.optDouble("lng", Double.NaN)
                if (!lat.isNaN() && !lng.isNaN()) GeoPoint(lat, lng) else null
            }
            val checks = mutableListOf<DemoExpectedCheck>()
            obj.optJSONArray("expectedChecks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val fId = item.optString("featureId")
                    if (fId.isNotBlank()) {
                        checks.add(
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
            DemoMetadata(
                thresholdsM = thresholds,
                selectionRadiusM = selRadius,
                sampleSiteName = siteObj?.optString("name")?.takeIf { it.isNotBlank() },
                sampleSiteAddress = siteObj?.optString("address")?.takeIf { it.isNotBlank() },
                sampleSiteScale = siteObj?.optString("scale")?.takeIf { it.isNotBlank() },
                sampleSiteOwnerCode = siteObj?.optString("ownerCode")?.takeIf { it.isNotBlank() },
                sampleSiteCenter = siteCenter,
                expectedChecks = checks,
                rawJson = raw
            )
        }.getOrNull()
    }
    return SurveyProject(
        id = id,
        name = name,
        description = description,
        isSample = isSample,
        sampleSignature = sampleSignature,
        demoMetadata = meta,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

private fun SurveyLayerEntity.toDomain() = SurveyLayer(
    id = id,
    projectId = projectId,
    layerId = layerId,
    name = name,
    colorHex = colorHex,
    visible = visible,
    displayOrder = displayOrder
)

private fun SurveyLayer.toEntity() = SurveyLayerEntity(
    id = id,
    projectId = projectId,
    layerId = layerId,
    name = name,
    colorHex = colorHex,
    visible = visible,
    displayOrder = displayOrder
)

private fun SurveyFeatureEntity.toDomainOrNull(): SurveyFeature? {
    val geomObj = runCatching { JSONObject(geometryJson) }.getOrNull() ?: return null
    val geom = GeoJsonCodec.parseGeometry(geomObj).getOrNull() ?: return null
    val props = runCatching {
        val obj = JSONObject(propertiesJson)
        val map = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.opt(k)
        }
        map
    }.getOrDefault(emptyMap())
    return SurveyFeature(
        id = featureId,
        projectId = projectId,
        layerId = layerId,
        featureCode = featureCode,
        name = name,
        role = FeatureRole.fromKey(roleKey),
        category = category,
        geometry = geom,
        properties = props,
        boundaryConfirmed = boundaryConfirmed,
        verificationSource = verificationSource,
        verificationDate = verificationDate,
        recordCode = recordCode,
        ownerId = ownerId,
        ownerStatus = ownerStatus,
        notes = notes,
        statusLabel = statusLabel,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

private fun SurveyFeature.toEntity(): SurveyFeatureEntity {
    val propsObj = JSONObject()
    properties.forEach { (k, v) -> if (v != null) propsObj.put(k, v) }
    return SurveyFeatureEntity(
        rowId = "${projectId}::${id}",
        featureId = id,
        projectId = projectId,
        layerId = layerId,
        featureCode = featureCode,
        name = name,
        roleKey = role.key,
        category = category,
        geometryType = geometry.type.geoJsonName,
        geometryJson = GeoJsonCodec.geometryToJson(geometry).toString(),
        propertiesJson = propsObj.toString(),
        boundaryConfirmed = boundaryConfirmed,
        verificationSource = verificationSource,
        verificationDate = verificationDate,
        recordCode = recordCode,
        ownerId = ownerId,
        ownerStatus = ownerStatus,
        notes = notes,
        statusLabel = statusLabel,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

private fun CscnProfileEntity.toDomain() = CscnFacilityProfile(
    projectId = projectId,
    facilityName = facilityName,
    address = address,
    scale = FacilityScale.fromKey(scaleKey),
    applyLargeScaleRulesWhenOther = applyLargeScaleRulesWhenOther,
    ownerCode = ownerCode,
    surveyDate = surveyDate,
    center = if (centerLat != null && centerLng != null) GeoPoint(centerLat, centerLng) else null,
    centerConfirmed = centerConfirmed,
    searchRadiusM = searchRadiusM,
    toleranceM = toleranceM,
    fieldIsolationNotes = fieldIsolationNotes
)

private fun CscnSourceShapeEntity.toDomainOrNull(): CscnMeasuredShape? {
    val geomObj = runCatching { JSONObject(geometryJson) }.getOrNull() ?: return null
    val geom = GeoJsonCodec.parseGeometry(geomObj).getOrNull() ?: return null
    return CscnMeasuredShape(
        id = id,
        roleLabel = roleLabel,
        geometry = geom,
        sourceType = GeometrySourceType.fromKey(sourceTypeKey),
        verificationDate = verificationDate,
        recordCode = recordCode
    )
}

fun CscnTargetStateEntity.decodeShapes(): List<CscnMeasuredShape> {
    val arr = runCatching { JSONArray(shapesJson) }.getOrNull() ?: return emptyList()
    val list = mutableListOf<CscnMeasuredShape>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val geom = o.optJSONObject("geometry")?.let { GeoJsonCodec.parseGeometry(it).getOrNull() } ?: continue
        list.add(
            CscnMeasuredShape(
                id = o.optString("id"),
                roleLabel = o.optString("roleLabel", "Ranh giới đối tượng"),
                geometry = geom,
                sourceType = GeometrySourceType.fromKey(o.optString("sourceTypeKey")),
                verificationDate = o.optString("verificationDate"),
                recordCode = o.optString("recordCode")
            )
        )
    }
    return list
}
