package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geojson.GeoJsonCodec
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnMeasuredShape
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FeatureRole
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GpsFix
import com.example.domain.model.SurveyFeature
import com.example.domain.model.TrackSample
import com.example.ui.viewmodel.DigitizingMode
import com.example.ui.viewmodel.MapCameraCommand
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

private const val SRC_FEATURES = "src_features"
private const val SRC_TRACK = "src_track"
private const val SRC_DRAFT = "src_draft"
private const val SRC_GPS = "src_gps"
private const val SRC_CSCN_RINGS = "src_cscn_rings"
private const val SRC_CSCN_SEARCH_RING = "src_cscn_search_ring"
private const val SRC_CSCN_MEASURES = "src_cscn_measures"
private const val SRC_CSCN_SOURCES = "src_cscn_sources"

private val BLANK_STYLE_JSON = """
{
  "version": 8,
  "name": "BanDoKhaoSatBlank",
  "sources": {},
  "layers": [
    {
      "id": "background",
      "type": "background",
      "paint": {
        "background-color": "#EEF3F0"
      }
    }
  ]
}
""".trimIndent()

@Composable
fun MapLibreMapView(
    features: List<SurveyFeature>,
    selectedFeatureId: String?,
    gpsFix: GpsFix?,
    trackSamples: List<TrackSample>,
    digitizingMode: DigitizingMode,
    cscnProfile: CscnFacilityProfile?,
    cscnSourceShapes: List<CscnMeasuredShape>,
    cscnTargets: List<CscnTargetDossier>,
    useOnlineBasemap: Boolean,
    onlineStyleUrl: String,
    cameraCommands: SharedFlow<MapCameraCommand>,
    onMapTap: (GeoPoint) -> Unit,
    onFeatureTap: (SurveyFeature) -> Unit,
    onOnlineBasemapError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val nativeMapReady = remember {
        if (isPreview) false else runCatching { MapLibre.getInstance(context); true }.getOrDefault(false)
    }

    if (!nativeMapReady) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Bản đồ vector cục bộ (MapLibre)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Hiển thị ${features.size} đối tượng đã lưu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val currentFeatures by rememberUpdatedState(features)
    val currentOnTap by rememberUpdatedState(onMapTap)
    val currentOnFeatureTap by rememberUpdatedState(onFeatureTap)
    val currentOnError by rememberUpdatedState(onOnlineBasemapError)

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(Bundle())
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    // Load or reload style when basemap mode changes
    LaunchedEffect(mapLibreMap, useOnlineBasemap, onlineStyleUrl) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val builder = if (useOnlineBasemap) {
            Style.Builder().fromUri(onlineStyleUrl)
        } else {
            Style.Builder().fromJson(BLANK_STYLE_JSON)
        }
        activeStyle = null
        map.setStyle(builder) { style ->
            ensureSurveyLayers(style)
            activeStyle = style
        }
    }

    // Push updated GeoJSON data to MapLibre sources whenever state changes
    LaunchedEffect(
        activeStyle,
        features,
        selectedFeatureId,
        gpsFix,
        trackSamples,
        digitizingMode,
        cscnProfile,
        cscnSourceShapes,
        cscnTargets
    ) {
        val style = activeStyle ?: return@LaunchedEffect
        (style.getSource(SRC_FEATURES) as? GeoJsonSource)?.setGeoJson(
            buildFeaturesGeoJson(features, selectedFeatureId)
        )
        (style.getSource(SRC_TRACK) as? GeoJsonSource)?.setGeoJson(
            buildTrackGeoJson(trackSamples)
        )
        (style.getSource(SRC_DRAFT) as? GeoJsonSource)?.setGeoJson(
            buildDraftGeoJson(digitizingMode)
        )
        (style.getSource(SRC_GPS) as? GeoJsonSource)?.setGeoJson(
            buildGpsGeoJson(gpsFix)
        )
        (style.getSource(SRC_CSCN_RINGS) as? GeoJsonSource)?.setGeoJson(
            buildReferenceRingsGeoJson(cscnProfile)
        )
        (style.getSource(SRC_CSCN_SEARCH_RING) as? GeoJsonSource)?.setGeoJson(
            buildSearchRingGeoJson(cscnProfile)
        )
        (style.getSource(SRC_CSCN_SOURCES) as? GeoJsonSource)?.setGeoJson(
            buildSourceShapesGeoJson(cscnSourceShapes)
        )
        (style.getSource(SRC_CSCN_MEASURES) as? GeoJsonSource)?.setGeoJson(
            buildShortestMeasureSegmentsGeoJson(cscnTargets)
        )
    }

    // Handle camera flyTo / fitBounds commands
    LaunchedEffect(mapLibreMap, cameraCommands) {
        cameraCommands.collect { cmd ->
            val map = mapLibreMap ?: return@collect
            when (cmd) {
                is MapCameraCommand.FlyTo -> {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(cmd.point.lat, cmd.point.lng),
                            cmd.zoom
                        ),
                        450
                    )
                }
                is MapCameraCommand.FitBounds -> {
                    val valid = cmd.points.filter { it.isValidWgs84() }
                    if (valid.size == 1) {
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(valid.first().lat, valid.first().lng),
                                16.5
                            ),
                            450
                        )
                    } else if (valid.size > 1) {
                        val builder = LatLngBounds.Builder()
                        valid.forEach { builder.include(LatLng(it.lat, it.lng)) }
                        val bounds = builder.build()
                        map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 96), 500)
                    }
                }
            }
        }
    }

    AndroidView(
        factory = {
            mapView.apply {
                addOnDidFailLoadingMapListener { errorMsg ->
                    if (useOnlineBasemap) {
                        currentOnError(errorMsg)
                    }
                }
                getMapAsync { map ->
                    mapLibreMap = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(10.7769, 106.7009))
                        .zoom(13.0)
                        .build()

                    val styleBuilder = if (useOnlineBasemap) {
                        Style.Builder().fromUri(onlineStyleUrl)
                    } else {
                        Style.Builder().fromJson(BLANK_STYLE_JSON)
                    }
                    map.setStyle(styleBuilder) { style ->
                        ensureSurveyLayers(style)
                        activeStyle = style
                    }

                    map.addOnMapClickListener { latLng ->
                        val screenPt = map.projection.toScreenLocation(latLng)
                        val queried = map.queryRenderedFeatures(
                            screenPt,
                            "lyr_features_point",
                            "lyr_features_line",
                            "lyr_features_fill"
                        )
                        val hitId = queried.firstOrNull()?.getStringProperty("featureId")
                        val hitFeature = hitId?.let { id -> currentFeatures.firstOrNull { it.id == id } }
                        if (hitFeature != null && digitizingMode is DigitizingMode.None) {
                            currentOnFeatureTap(hitFeature)
                        } else {
                            currentOnTap(GeoPoint(latLng.latitude, latLng.longitude))
                        }
                        true
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize()
    )
}

private fun ensureSurveyLayers(style: Style) {
    fun addEmptySource(id: String) {
        if (style.getSource(id) == null) {
            style.addSource(GeoJsonSource(id, """{"type":"FeatureCollection","features":[]}"""))
        }
    }
    addEmptySource(SRC_CSCN_SEARCH_RING)
    addEmptySource(SRC_CSCN_RINGS)
    addEmptySource(SRC_FEATURES)
    addEmptySource(SRC_CSCN_SOURCES)
    addEmptySource(SRC_TRACK)
    addEmptySource(SRC_CSCN_MEASURES)
    addEmptySource(SRC_DRAFT)
    addEmptySource(SRC_GPS)

    if (style.getLayer("lyr_search_ring_fill") == null) {
        style.addLayer(
            FillLayer("lyr_search_ring_fill", SRC_CSCN_SEARCH_RING).withProperties(
                PropertyFactory.fillColor(AndroidColor.parseColor("#B86B11")),
                PropertyFactory.fillOpacity(0.05f)
            )
        )
        style.addLayer(
            LineLayer("lyr_search_ring_line", SRC_CSCN_SEARCH_RING).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#B86B11")),
                PropertyFactory.lineWidth(2.0f),
                PropertyFactory.lineDasharray(arrayOf(4f, 3f))
            )
        )
    }

    if (style.getLayer("lyr_ref_rings_line") == null) {
        style.addLayer(
            LineLayer("lyr_ref_rings_line", SRC_CSCN_RINGS).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#00796B")),
                PropertyFactory.lineWidth(1.6f),
                PropertyFactory.lineDasharray(arrayOf(2f, 2f))
            )
        )
    }

    if (style.getLayer("lyr_features_fill") == null) {
        style.addLayer(
            FillLayer("lyr_features_fill", SRC_FEATURES).withProperties(
                PropertyFactory.fillColor(AndroidColor.parseColor("#2E7D32")),
                PropertyFactory.fillOpacity(0.24f)
            )
        )
        style.addLayer(
            LineLayer("lyr_features_line", SRC_FEATURES).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#1E6B9E")),
                PropertyFactory.lineWidth(2.6f)
            )
        )
        style.addLayer(
            CircleLayer("lyr_features_point", SRC_FEATURES).withProperties(
                PropertyFactory.circleColor(AndroidColor.parseColor("#0F5C54")),
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                PropertyFactory.circleStrokeWidth(2f)
            )
        )
        style.addLayer(
            SymbolLayer("lyr_features_label", SRC_FEATURES).withProperties(
                PropertyFactory.textField("{label}"),
                PropertyFactory.textSize(11f),
                PropertyFactory.textColor(AndroidColor.parseColor("#171D1B")),
                PropertyFactory.textHaloColor(AndroidColor.WHITE),
                PropertyFactory.textHaloWidth(1.5f),
                PropertyFactory.textOffset(arrayOf(0f, 1.3f))
            )
        )
    }

    if (style.getLayer("lyr_cscn_sources_fill") == null) {
        style.addLayer(
            FillLayer("lyr_cscn_sources_fill", SRC_CSCN_SOURCES).withProperties(
                PropertyFactory.fillColor(AndroidColor.parseColor("#D84315")),
                PropertyFactory.fillOpacity(0.32f)
            )
        )
        style.addLayer(
            LineLayer("lyr_cscn_sources_line", SRC_CSCN_SOURCES).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#BF360C")),
                PropertyFactory.lineWidth(2.8f)
            )
        )
    }

    if (style.getLayer("lyr_track_line") == null) {
        style.addLayer(
            LineLayer("lyr_track_line", SRC_TRACK).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#0277BD")),
                PropertyFactory.lineWidth(3.5f)
            )
        )
    }

    if (style.getLayer("lyr_cscn_measure_line") == null) {
        style.addLayer(
            LineLayer("lyr_cscn_measure_line", SRC_CSCN_MEASURES).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#D32F2F")),
                PropertyFactory.lineWidth(2.8f),
                PropertyFactory.lineDasharray(arrayOf(3f, 2f))
            )
        )
        style.addLayer(
            CircleLayer("lyr_cscn_measure_pts", SRC_CSCN_MEASURES).withProperties(
                PropertyFactory.circleColor(AndroidColor.parseColor("#D32F2F")),
                PropertyFactory.circleRadius(5f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                PropertyFactory.circleStrokeWidth(1.5f)
            )
        )
    }

    if (style.getLayer("lyr_draft_fill") == null) {
        style.addLayer(
            FillLayer("lyr_draft_fill", SRC_DRAFT).withProperties(
                PropertyFactory.fillColor(AndroidColor.parseColor("#E08E26")),
                PropertyFactory.fillOpacity(0.25f)
            )
        )
        style.addLayer(
            LineLayer("lyr_draft_line", SRC_DRAFT).withProperties(
                PropertyFactory.lineColor(AndroidColor.parseColor("#B86B11")),
                PropertyFactory.lineWidth(2.6f)
            )
        )
        style.addLayer(
            CircleLayer("lyr_draft_pts", SRC_DRAFT).withProperties(
                PropertyFactory.circleColor(AndroidColor.parseColor("#B86B11")),
                PropertyFactory.circleRadius(6f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                PropertyFactory.circleStrokeWidth(2f)
            )
        )
    }

    if (style.getLayer("lyr_gps_puck") == null) {
        style.addLayer(
            CircleLayer("lyr_gps_puck", SRC_GPS).withProperties(
                PropertyFactory.circleColor(AndroidColor.parseColor("#1976D2")),
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                PropertyFactory.circleStrokeWidth(2.5f)
            )
        )
    }
}

private fun buildFeaturesGeoJson(features: List<SurveyFeature>, selectedId: String?): String {
    val arr = JSONArray()
    features.forEach { f ->
        val fObj = JSONObject()
        fObj.put("type", "Feature")
        fObj.put("id", f.id)
        fObj.put("geometry", GeoJsonCodec.geometryToJson(f.geometry))
        fObj.put("properties", JSONObject().apply {
            put("featureId", f.id)
            put("label", if (f.id == selectedId) "★ ${f.name}" else f.name)
            put("role", f.role.key)
            put("selected", f.id == selectedId)
        })
        arr.put(fObj)
    }
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildTrackGeoJson(samples: List<TrackSample>): String {
    if (samples.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    val bySeg = samples.groupBy { it.segmentIndex }.toSortedMap()
    val arr = JSONArray()
    bySeg.values.forEach { seg ->
        if (seg.size >= 2) {
            val geom = GeoGeometry.LineString(seg.map { it.point })
            arr.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("geometry", GeoJsonCodec.geometryToJson(geom))
                    .put("properties", JSONObject())
            )
        }
    }
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildDraftGeoJson(mode: DigitizingMode): String {
    if (mode !is DigitizingMode.Drawing || mode.vertices.isEmpty()) {
        return """{"type":"FeatureCollection","features":[]}"""
    }
    val arr = JSONArray()
    mode.vertices.forEach { pt ->
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Point(pt)))
                .put("properties", JSONObject())
        )
    }
    if (mode.vertices.size >= 2) {
        val lineOrPoly = if (mode.targetType == com.example.domain.model.GeometryType.POLYGON && mode.vertices.size >= 3) {
            GeoGeometry.Polygon(mode.vertices)
        } else {
            GeoGeometry.LineString(mode.vertices)
        }
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(lineOrPoly))
                .put("properties", JSONObject())
        )
    }
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildGpsGeoJson(fix: GpsFix?): String {
    if (fix == null) return """{"type":"FeatureCollection","features":[]}"""
    val arr = JSONArray().put(
        JSONObject()
            .put("type", "Feature")
            .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Point(fix.point)))
            .put("properties", JSONObject())
    )
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildReferenceRingsGeoJson(profile: CscnFacilityProfile?): String {
    val center = profile?.center ?: return """{"type":"FeatureCollection","features":[]}"""
    val arr = JSONArray()
    listOf(50.0, 400.0, 500.0).forEach { r ->
        val ring = GeodesicCalculator.createGeodesicCircleRing(center, r)
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.LineString(ring)))
                .put("properties", JSONObject().put("label", "Vòng tham chiếu ${r.toInt()} m"))
        )
    }
    arr.put(
        JSONObject()
            .put("type", "Feature")
            .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Point(center)))
            .put("properties", JSONObject().put("label", profile.facilityName.ifBlank { "Tâm cơ sở CSCN" }))
    )
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildSearchRingGeoJson(profile: CscnFacilityProfile?): String {
    val center = profile?.center ?: return """{"type":"FeatureCollection","features":[]}"""
    val ring = GeodesicCalculator.createGeodesicCircleRing(center, profile.searchRadiusM.toDouble())
    val arr = JSONArray().put(
        JSONObject()
            .put("type", "Feature")
            .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Polygon(ring)))
            .put("properties", JSONObject().put("label", "Phạm vi tìm ${profile.searchRadiusM} m"))
    )
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildSourceShapesGeoJson(shapes: List<CscnMeasuredShape>): String {
    if (shapes.isEmpty()) return """{"type":"FeatureCollection","features":[]}"""
    val arr = JSONArray()
    shapes.forEach { s ->
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(s.geometry))
                .put("properties", JSONObject().put("label", s.roleLabel))
        )
    }
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}

private fun buildShortestMeasureSegmentsGeoJson(targets: List<CscnTargetDossier>): String {
    val arr = JSONArray()
    targets.forEach { t ->
        val m = t.measurement ?: return@forEach
        if (!t.includedInDossier) return@forEach
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.LineString(listOf(m.endpoint1, m.endpoint2))))
                .put("properties", JSONObject().put("label", "${String.format("%.1f", m.rawDistanceM)} m"))
        )
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Point(m.endpoint1)))
                .put("properties", JSONObject())
        )
        arr.put(
            JSONObject()
                .put("type", "Feature")
                .put("geometry", GeoJsonCodec.geometryToJson(GeoGeometry.Point(m.endpoint2)))
                .put("properties", JSONObject())
        )
    }
    return JSONObject().put("type", "FeatureCollection").put("features", arr).toString()
}
