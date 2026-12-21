package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BandoSurveyApp
import com.example.data.local.AppPreferences
import com.example.data.local.TrackSessionEntity
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.geo.Vn2000Transform
import com.example.domain.geojson.GeoJsonCodec
import com.example.domain.model.ControlPointCheck
import com.example.domain.model.FeatureRole
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometryType
import com.example.domain.model.GeometryValidationResult
import com.example.domain.model.GpsFix
import com.example.domain.model.SurveyFeature
import com.example.domain.model.SurveyLayer
import com.example.domain.model.SurveyProject
import com.example.domain.model.TrackRecordingState
import com.example.domain.model.TrackSample
import com.example.domain.model.Vn2000Configuration
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed class DigitizingMode {
    data object None : DigitizingMode()
    data class Drawing(
        val targetType: GeometryType,
        val vertices: List<GeoPoint> = emptyList(),
        val editingFeatureId: String? = null,
        val featureName: String = "",
        val featureCode: String = "",
        val layerId: String = "lop_mac_dinh",
        val cscnTargetCallbackId: String? = null,
        val cscnSourceShapeMode: Boolean = false
    ) : DigitizingMode()
}

sealed class MapCameraCommand {
    data class FlyTo(val point: GeoPoint, val zoom: Double = 16.5) : MapCameraCommand()
    data class FitBounds(val points: List<GeoPoint>) : MapCameraCommand()
}

data class GeoJsonImportPreview(
    val fileName: String,
    val rawJson: String,
    val parsed: GeoJsonCodec.ParsedGeoJson
)

sealed class SampleLoadPrompt {
    data object MissingSampleAsset : SampleLoadPrompt()
    data class DuplicateSampleExists(val existingProjects: List<SurveyProject>, val rawJson: String) : SampleLoadPrompt()
}

@OptIn(ExperimentalCoroutinesApi::class)
class SurveyViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BandoSurveyApp
    val repository = app.repository
    private val preferences = app.preferences
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(application)

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    val projects: StateFlow<List<SurveyProject>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProject: StateFlow<SurveyProject?> = _activeProjectId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeProject(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val layers: StateFlow<List<SurveyLayer>> = _activeProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeLayers(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val features: StateFlow<List<SurveyFeature>> = _activeProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeFeatures(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTrackSession: StateFlow<TrackSessionEntity?> = _activeProjectId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeActiveTrackSession(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeTrackSamples: StateFlow<List<TrackSample>> = activeTrackSession
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else repository.observeTrackSamples(session.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val useOnlineBasemap: StateFlow<Boolean> = preferences.useOnlineBasemap
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val onlineStyleUrl: StateFlow<String> = preferences.onlineStyleUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences.DEFAULT_ONLINE_STYLE_URL)

    val vn2000Config: StateFlow<Vn2000Configuration> = preferences.vn2000Config
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Vn2000Configuration())

    private val _selectedFeatureId = MutableStateFlow<String?>(null)
    val selectedFeatureId: StateFlow<String?> = _selectedFeatureId.asStateFlow()

    val selectedFeature: StateFlow<SurveyFeature?> = combine(features, _selectedFeatureId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterLayerId = MutableStateFlow<String?>(null)
    val filterLayerId: StateFlow<String?> = _filterLayerId.asStateFlow()

    val filteredFeatures: StateFlow<List<SurveyFeature>> =
        combine(features, layers, _searchQuery, _filterLayerId) { featList, layerList, q, layerFilter ->
            val visibleIds = layerList.filter { it.visible }.map { it.layerId }.toSet()
            val query = q.trim().lowercase()
            featList.filter { f ->
                val matchesVisibility = visibleIds.isEmpty() || f.layerId in visibleIds
                val matchesLayerFilter = layerFilter == null || f.layerId == layerFilter
                val matchesQuery = query.isEmpty() ||
                    f.name.lowercase().contains(query) ||
                    f.featureCode.lowercase().contains(query) ||
                    f.id.lowercase().contains(query)
                matchesVisibility && matchesLayerFilter && matchesQuery
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _gpsFix = MutableStateFlow<GpsFix?>(null)
    val gpsFix: StateFlow<GpsFix?> = _gpsFix.asStateFlow()

    private val _locationPermissionDenied = MutableStateFlow(false)
    val locationPermissionDenied: StateFlow<Boolean> = _locationPermissionDenied.asStateFlow()

    private val _digitizingMode = MutableStateFlow<DigitizingMode>(DigitizingMode.None)
    val digitizingMode: StateFlow<DigitizingMode> = _digitizingMode.asStateFlow()

    private val _mapPickModeLabel = MutableStateFlow<String?>(null)
    val mapPickModeLabel: StateFlow<String?> = _mapPickModeLabel.asStateFlow()

    private var onMapPointPickedCallback: ((GeoPoint) -> Unit)? = null

    private val _draftValidation = MutableStateFlow<GeometryValidationResult?>(null)
    val draftValidation: StateFlow<GeometryValidationResult?> = _draftValidation.asStateFlow()

    private val _importPreview = MutableStateFlow<GeoJsonImportPreview?>(null)
    val importPreview: StateFlow<GeoJsonImportPreview?> = _importPreview.asStateFlow()

    private val _samplePrompt = MutableStateFlow<SampleLoadPrompt?>(null)
    val samplePrompt: StateFlow<SampleLoadPrompt?> = _samplePrompt.asStateFlow()

    private val _uiMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessage: SharedFlow<String> = _uiMessage.asSharedFlow()

    private val _cameraCommand = MutableSharedFlow<MapCameraCommand>(extraBufferCapacity = 8)
    val cameraCommand: SharedFlow<MapCameraCommand> = _cameraCommand.asSharedFlow()

    private val _basemapErrorMessage = MutableStateFlow<String?>(null)
    val basemapErrorMessage: StateFlow<String?> = _basemapErrorMessage.asStateFlow()

    private var locationCallback: LocationCallback? = null

    init {
        viewModelScope.launch {
            preferences.activeProjectId.collect { savedId ->
                if (savedId != null && repository.observeProject(savedId).let { true }) {
                    if (_activeProjectId.value == null) {
                        val ensured = repository.ensureInitialProjectExists()
                        val target = savedId.takeIf { id ->
                            projects.value.any { it.id == id } || id == ensured
                        } ?: ensured
                        _activeProjectId.value = target
                    }
                } else if (_activeProjectId.value == null) {
                    val id = repository.ensureInitialProjectExists()
                    _activeProjectId.value = id
                }
            }
        }
    }

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            _activeProjectId.value = projectId
            _selectedFeatureId.value = null
            _filterLayerId.value = null
            preferences.setActiveProjectId(projectId)
            zoomToProjectBounds()
        }
    }

    fun createNewProject(name: String, description: String) {
        viewModelScope.launch {
            val id = repository.createBlankProject(name, description)
            _activeProjectId.value = id
            _selectedFeatureId.value = null
            _uiMessage.tryEmit("Đã tạo dự án \"$name\"")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            val fallback = repository.ensureInitialProjectExists()
            if (_activeProjectId.value == projectId) {
                _activeProjectId.value = fallback
                preferences.setActiveProjectId(fallback)
            }
            _uiMessage.tryEmit("Đã xóa dự án.")
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilterLayer(layerId: String?) {
        _filterLayerId.value = layerId
    }

    fun toggleLayerVisibility(layer: SurveyLayer) {
        viewModelScope.launch {
            repository.toggleLayerVisibility(layer.id, !layer.visible)
        }
    }

    fun selectFeature(feature: SurveyFeature?) {
        _selectedFeatureId.value = feature?.id
        if (feature != null) {
            val pts = feature.geometry.allPoints()
            if (pts.size == 1) {
                _cameraCommand.tryEmit(MapCameraCommand.FlyTo(pts.first(), 17.0))
            } else if (pts.size > 1) {
                _cameraCommand.tryEmit(MapCameraCommand.FitBounds(pts))
            }
        }
    }

    fun zoomToProjectBounds() {
        val pts = features.value.flatMap { it.geometry.allPoints() }
        if (pts.isNotEmpty()) {
            _cameraCommand.tryEmit(MapCameraCommand.FitBounds(pts))
        } else {
            // Default TP.HCM region overview
            _cameraCommand.tryEmit(MapCameraCommand.FlyTo(GeoPoint(10.7769, 106.7009), 12.5))
        }
    }

    fun flyToPoint(point: GeoPoint, zoom: Double = 16.5) {
        _cameraCommand.tryEmit(MapCameraCommand.FlyTo(point, zoom))
    }

    fun fitPoints(points: List<GeoPoint>) {
        if (points.size == 1) {
            _cameraCommand.tryEmit(MapCameraCommand.FlyTo(points.first(), 17.0))
        } else if (points.size > 1) {
            _cameraCommand.tryEmit(MapCameraCommand.FitBounds(points))
        }
    }

    // Basemap switching & fallback
    fun setBasemapMode(useOnline: Boolean, urlInput: String? = null) {
        val trimmed = urlInput?.trim()
        if (useOnline && !trimmed.isNullOrEmpty()) {
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            val valid = uri != null && uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
            if (!valid) {
                _basemapErrorMessage.value = "URL nền bản đồ không hợp lệ (yêu cầu https://). Đã giữ chế độ nền trơn cục bộ."
                viewModelScope.launch { preferences.setBasemapMode(false) }
                return
            }
        }
        _basemapErrorMessage.value = null
        viewModelScope.launch {
            preferences.setBasemapMode(useOnline, trimmed)
        }
    }

    fun onOnlineBasemapLoadFailed(errorMsg: String) {
        _basemapErrorMessage.value = "Không tải được nền trực tuyến ($errorMsg). Đã tự động quay về chế độ cục bộ."
        viewModelScope.launch {
            preferences.setBasemapMode(false)
        }
    }

    // Location & GPS tracking
    fun onLocationPermissionResult(granted: Boolean, startTrackAfter: Boolean = false) {
        _locationPermissionDenied.value = !granted
        if (granted) {
            requestSingleLocationUpdate()
            if (startTrackAfter) {
                startTrackRecording()
            }
        } else {
            _uiMessage.tryEmit("Quyền vị trí bị từ chối. Bạn vẫn có thể chạm bản đồ hoặc nhập tọa độ thủ công.")
        }
    }

    @SuppressLint("MissingPermission")
    fun requestSingleLocationUpdate(onFixed: ((GpsFix) -> Unit)? = null) {
        runCatching {
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        val fix = GpsFix(
                            point = GeoPoint(loc.latitude, loc.longitude),
                            accuracyMeters = loc.accuracy,
                            timestampMs = loc.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            provider = loc.provider ?: "FusedGPS"
                        )
                        _gpsFix.value = fix
                        _cameraCommand.tryEmit(MapCameraCommand.FlyTo(fix.point, 17.0))
                        onFixed?.invoke(fix)
                    } else {
                        _uiMessage.tryEmit("Chưa nhận được tín hiệu GPS. Vui lòng thử lại hoặc nhập thủ công.")
                    }
                }
                .addOnFailureListener {
                    _uiMessage.tryEmit("Không lấy được vị trí GPS: ${it.localizedMessage ?: "lỗi thiết bị"}")
                }
        }.onFailure {
            _uiMessage.tryEmit("Cần cấp quyền vị trí để định vị GPS.")
        }
    }

    @SuppressLint("MissingPermission")
    fun startTrackRecording() {
        val projectId = _activeProjectId.value ?: return
        viewModelScope.launch {
            val existing = activeTrackSession.value
            val session = if (existing != null && existing.state == TrackRecordingState.PAUSED.name) {
                repository.resumeTrackSession(existing)
                existing.copy(state = TrackRecordingState.RECORDING.name, currentSegmentIndex = existing.currentSegmentIndex + 1)
            } else if (existing == null) {
                repository.startTrackSession(projectId, "Tuyến khảo sát ${System.currentTimeMillis() % 10000}")
            } else {
                existing
            }
            startLocationUpdatesForTrack(session.id)
            _uiMessage.tryEmit("Đang ghi tuyến khảo sát (chế độ hiển thị trực tiếp).")
        }
    }

    fun pauseTrackRecording(fromBackground: Boolean = false) {
        val session = activeTrackSession.value ?: return
        if (session.state != TrackRecordingState.RECORDING.name) return
        stopLocationUpdatesForTrack()
        viewModelScope.launch {
            repository.pauseTrackSession(session)
            _uiMessage.tryEmit(
                if (fromBackground) "Ứng dụng vào nền: đã tạm dừng ghi tuyến an toàn và lưu mẫu."
                else "Đã tạm dừng ghi tuyến (sẽ tạo đoạn mới khi tiếp tục)."
            )
        }
    }

    fun finishTrackRecording() {
        val session = activeTrackSession.value ?: return
        stopLocationUpdatesForTrack()
        viewModelScope.launch {
            val saved = repository.finishTrackSession(session)
            if (saved != null) {
                _selectedFeatureId.value = saved.id
                _uiMessage.tryEmit("Đã lưu tuyến khảo sát \"${saved.name}\".")
            } else {
                _uiMessage.tryEmit("Tuyến chưa đủ điểm (cần ít nhất 2 mẫu trong một đoạn) nên đã hủy.")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdatesForTrack(sessionId: String) {
        stopLocationUpdatesForTrack()
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
            .setMinUpdateIntervalMillis(1500L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val fix = GpsFix(
                    point = GeoPoint(loc.latitude, loc.longitude),
                    accuracyMeters = loc.accuracy,
                    timestampMs = loc.time.takeIf { it > 0 } ?: System.currentTimeMillis()
                )
                _gpsFix.value = fix
                val currentSess = activeTrackSession.value ?: return
                if (currentSess.id == sessionId && currentSess.state == TrackRecordingState.RECORDING.name) {
                    viewModelScope.launch {
                        repository.appendTrackSample(
                            sessionId = sessionId,
                            segmentIndex = currentSess.currentSegmentIndex,
                            sample = TrackSample(
                                point = fix.point,
                                accuracyMeters = fix.accuracyMeters,
                                timestampMs = fix.timestampMs,
                                segmentIndex = currentSess.currentSegmentIndex
                            )
                        )
                    }
                }
            }
        }
        locationCallback = callback
        runCatching {
            fusedClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
        }
    }

    private fun stopLocationUpdatesForTrack() {
        locationCallback?.let { runCatching { fusedClient.removeLocationUpdates(it) } }
        locationCallback = null
    }

    // Map picking & Digitizing
    fun requestMapPointPick(label: String, onPicked: (GeoPoint) -> Unit) {
        onMapPointPickedCallback = onPicked
        _mapPickModeLabel.value = label
    }

    fun cancelMapPointPick() {
        onMapPointPickedCallback = null
        _mapPickModeLabel.value = null
    }

    fun startDigitizing(
        type: GeometryType,
        editingFeature: SurveyFeature? = null,
        cscnTargetId: String? = null,
        cscnSourceShapeMode: Boolean = false
    ) {
        val initialVertices = when (val g = editingFeature?.geometry) {
            is GeoGeometry.Point -> listOf(g.point)
            is GeoGeometry.LineString -> g.points
            is GeoGeometry.Polygon -> g.exterior.dropLastWhile { it == g.exterior.firstOrNull() }
            else -> emptyList()
        }
        val mode = DigitizingMode.Drawing(
            targetType = type,
            vertices = initialVertices,
            editingFeatureId = editingFeature?.id,
            featureName = editingFeature?.name ?: "",
            featureCode = editingFeature?.featureCode ?: "",
            layerId = editingFeature?.layerId ?: "lop_mac_dinh",
            cscnTargetCallbackId = cscnTargetId,
            cscnSourceShapeMode = cscnSourceShapeMode
        )
        _digitizingMode.value = mode
        recomputeDraftValidation(mode)
    }

    fun onMapTapped(point: GeoPoint) {
        val pickCb = onMapPointPickedCallback
        if (pickCb != null) {
            onMapPointPickedCallback = null
            _mapPickModeLabel.value = null
            pickCb(point)
            return
        }
        val current = _digitizingMode.value
        if (current is DigitizingMode.Drawing) {
            val updatedVertices = if (current.targetType == GeometryType.POINT) {
                listOf(point)
            } else {
                current.vertices + point
            }
            val next = current.copy(vertices = updatedVertices)
            _digitizingMode.value = next
            recomputeDraftValidation(next)
        }
    }

    fun undoLastVertex() {
        val current = _digitizingMode.value
        if (current is DigitizingMode.Drawing && current.vertices.isNotEmpty()) {
            val next = current.copy(vertices = current.vertices.dropLast(1))
            _digitizingMode.value = next
            recomputeDraftValidation(next)
        }
    }

    fun cancelDigitizing() {
        _digitizingMode.value = DigitizingMode.None
        _draftValidation.value = null
    }

    fun addManualVertex(lat: Double, lng: Double) {
        val pt = GeoPoint(lat, lng)
        if (!pt.isValidWgs84()) {
            _uiMessage.tryEmit("Tọa độ ngoài phạm vi WGS84 (Vĩ độ [-90, 90], Kinh độ [-180, 180]).")
            return
        }
        onMapTapped(pt)
        flyToPoint(pt, 17.0)
    }

    fun buildGeometryFromDraft(mode: DigitizingMode.Drawing): GeoGeometry? {
        return when (mode.targetType) {
            GeometryType.POINT -> mode.vertices.firstOrNull()?.let { GeoGeometry.Point(it) }
            GeometryType.LINE_STRING -> if (mode.vertices.size >= 2) GeoGeometry.LineString(mode.vertices) else null
            GeometryType.POLYGON -> if (mode.vertices.size >= 3) GeoGeometry.Polygon(mode.vertices) else null
            else -> null
        }
    }

    private fun recomputeDraftValidation(mode: DigitizingMode.Drawing) {
        val geom = buildGeometryFromDraft(mode)
        _draftValidation.value = if (geom != null) {
            JtsGeometryEngine.validateAndMeasure(geom)
        } else {
            val need = when (mode.targetType) {
                GeometryType.POINT -> 1
                GeometryType.LINE_STRING -> 2
                GeometryType.POLYGON -> 3
                else -> 1
            }
            GeometryValidationResult(
                isValid = false,
                errors = listOf("Đã chọn ${mode.vertices.size}/$need đỉnh tối thiểu cho ${mode.targetType.displayVi}.")
            )
        }
    }

    fun saveDigitizedFeature(
        name: String,
        code: String,
        layerId: String,
        notes: String = "",
        onSavedGeometry: ((GeoGeometry) -> Unit)? = null
    ) {
        val mode = _digitizingMode.value as? DigitizingMode.Drawing ?: return
        val projectId = _activeProjectId.value ?: return
        val geom = buildGeometryFromDraft(mode) ?: run {
            _uiMessage.tryEmit("Chưa đủ đỉnh để tạo ${mode.targetType.displayVi}.")
            return
        }
        val validation = JtsGeometryEngine.validateAndMeasure(geom)
        if (!validation.isValid) {
            _uiMessage.tryEmit(validation.errors.joinToString("; "))
            return
        }

        if (onSavedGeometry != null) {
            cancelDigitizing()
            onSavedGeometry(geom)
            return
        }

        viewModelScope.launch {
            val existing = mode.editingFeatureId?.let { id -> features.value.firstOrNull { it.id == id } }
            val featId = existing?.id ?: "feat_${UUID.randomUUID().toString().take(8)}"
            val cleanName = name.trim().ifEmpty { "${mode.targetType.displayVi} khảo sát" }
            val cleanCode = code.trim().ifEmpty { featId.uppercase() }
            val feature = SurveyFeature(
                id = featId,
                projectId = projectId,
                layerId = layerId.ifBlank { "lop_mac_dinh" },
                featureCode = cleanCode,
                name = cleanName,
                role = existing?.role ?: FeatureRole.NONE,
                category = existing?.category,
                geometry = geom,
                properties = existing?.properties ?: emptyMap(),
                boundaryConfirmed = existing?.boundaryConfirmed ?: true,
                notes = notes.trim().ifBlank { existing?.notes },
                statusLabel = "Đã lưu"
            )
            repository.saveFeature(feature)
            _selectedFeatureId.value = feature.id
            cancelDigitizing()
            _uiMessage.tryEmit("Đã lưu đối tượng \"$cleanName\".")
        }
    }

    fun deleteFeature(feature: SurveyFeature) {
        viewModelScope.launch {
            repository.deleteFeature(feature.projectId, feature.id)
            if (_selectedFeatureId.value == feature.id) _selectedFeatureId.value = null
            _uiMessage.tryEmit("Đã xóa đối tượng \"${feature.name}\".")
        }
    }

    // Sample GeoJSON & SAF Import/Export
    fun openSampleDataFlow() {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) { repository.readBundledSampleGeoJsonOrNull() }
            if (raw == null) {
                _samplePrompt.value = SampleLoadPrompt.MissingSampleAsset
                return@launch
            }
            val existingSamples = repository.getExistingSampleProjects()
            if (existingSamples.isNotEmpty()) {
                _samplePrompt.value = SampleLoadPrompt.DuplicateSampleExists(existingSamples, raw)
            } else {
                createSampleProjectNow(raw)
            }
        }
    }

    fun dismissSamplePrompt() {
        _samplePrompt.value = null
    }

    fun createSampleProjectNow(rawJson: String, nameSuffix: String = "") {
        viewModelScope.launch {
            _samplePrompt.value = null
            val res = repository.createSampleProjectFromGeoJson(
                rawJson = rawJson,
                projectName = "Dữ liệu mẫu · TP.HCM$nameSuffix"
            )
            res.onSuccess { newId ->
                _activeProjectId.value = newId
                _uiMessage.tryEmit("Đã nạp dự án dữ liệu mẫu (chế độ giả lập).")
                zoomToProjectBounds()
            }.onFailure { err ->
                _uiMessage.tryEmit("Không thể nạp dữ liệu mẫu: ${err.message}")
            }
        }
    }

    fun previewGeoJsonFromUri(uri: Uri, displayName: String) {
        val projectId = _activeProjectId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > GeoJsonCodec.MAX_GEOJSON_BYTES) {
                            error("Tệp vượt quá giới hạn dung lượng 15 MB của ứng dụng.")
                        }
                    }
                    val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Không thể đọc nội dung tệp từ URI đã chọn.")
                    text
                }
            }
            result.onFailure { err ->
                _uiMessage.tryEmit("Lỗi đọc tệp GeoJSON: ${err.message}")
            }.onSuccess { raw ->
                val parsed = withContext(Dispatchers.Default) {
                    GeoJsonCodec.parseFeatureCollection(raw, projectId)
                }
                _importPreview.value = GeoJsonImportPreview(
                    fileName = displayName,
                    rawJson = raw,
                    parsed = parsed
                )
            }
        }
    }

    fun confirmImportPreview(asNewSampleProject: Boolean = false) {
        val preview = _importPreview.value ?: return
        val projectId = _activeProjectId.value ?: return
        _importPreview.value = null
        if (preview.parsed.features.isEmpty()) {
            _uiMessage.tryEmit("Không có đối tượng hợp lệ để nhập. Cơ sở dữ liệu được giữ nguyên.")
            return
        }
        viewModelScope.launch {
            if (asNewSampleProject || preview.parsed.demoMetadata != null) {
                createSampleProjectNow(preview.rawJson)
            } else {
                repository.importParsedGeoJsonIntoProject(projectId, preview.parsed)
                _uiMessage.tryEmit("Đã nhập ${preview.parsed.features.size} đối tượng vào dự án.")
                zoomToProjectBounds()
            }
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    fun exportActiveProjectGeoJsonToUri(uri: Uri) {
        val projectId = _activeProjectId.value ?: return
        viewModelScope.launch {
            val content = withContext(Dispatchers.Default) { repository.exportProjectGeoJson(projectId) }
            if (content == null) {
                _uiMessage.tryEmit("Không tìm thấy dữ liệu dự án để xuất.")
                return@launch
            }
            val writeRes = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("Không thể mở luồng ghi tệp.")
                }
            }
            writeRes.onSuccess {
                _uiMessage.tryEmit("Đã xuất GeoJSON (WGS84, UTF-8) thành công.")
            }.onFailure {
                _uiMessage.tryEmit("Lỗi xuất GeoJSON: ${it.message}")
            }
        }
    }

    // VN-2000 Configuration
    fun saveAndVerifyVn2000Config(config: Vn2000Configuration, controlPoint: ControlPointCheck?) {
        val verifiedControl = controlPoint?.let { Vn2000Transform.evaluateControlPoint(config, it) }
        val finalConfig = config.copy(controlPoint = verifiedControl)
        viewModelScope.launch {
            preferences.saveVn2000Config(finalConfig)
            if (finalConfig.isVerifiedAndReady()) {
                _uiMessage.tryEmit("Cấu hình VN-2000 đã kiểm chứng thành công (sai số ${String.format("%.3f", verifiedControl?.measuredErrorM ?: 0.0)} m).")
            } else {
                _uiMessage.tryEmit("Chưa đạt kiểm chứng VN-2000: vui lòng kiểm tra tham số datum và điểm đối chứng.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopLocationUpdatesForTrack()
    }
}
