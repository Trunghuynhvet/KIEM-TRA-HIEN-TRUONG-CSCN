package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BandoSurveyApp
import com.example.data.local.CscnTargetStateEntity
import com.example.data.local.decodeShapes
import com.example.domain.cscn.CscnComplianceEngine
import com.example.domain.cscn.CsvExporter
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.GoogleMapsUrlParser
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnMeasuredShape
import com.example.domain.model.CscnStep
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FacilityScale
import com.example.domain.model.FeatureRole
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.OwnershipStatus
import com.example.domain.model.PlacesCandidate
import com.example.domain.model.SourceQueryStatus
import com.example.domain.model.SurveyFeature
import com.example.domain.model.SurveyProject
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CscnViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BandoSurveyApp
    private val repository = app.repository
    private val placesService = app.placesService

    private val _projectId = MutableStateFlow<String?>(null)

    private val _currentStep = MutableStateFlow(CscnStep.LOCATE_FACILITY)
    val currentStep: StateFlow<CscnStep> = _currentStep.asStateFlow()

    private val activeProject: StateFlow<SurveyProject?> = _projectId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeProject(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val profile: StateFlow<CscnFacilityProfile?> = _projectId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeCscnProfile(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val sourceShapes: StateFlow<List<CscnMeasuredShape>> = _projectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeCscnSourceShapes(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val projectFeatures: StateFlow<List<SurveyFeature>> = _projectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeFeatures(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val targetStates: StateFlow<List<CscnTargetStateEntity>> = _projectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeCscnTargetStates(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _urlParseFeedback = MutableStateFlow<GoogleMapsUrlParser.ParseResult?>(null)
    val urlParseFeedback: StateFlow<GoogleMapsUrlParser.ParseResult?> = _urlParseFeedback.asStateFlow()

    private val _placesCandidates = MutableStateFlow<List<PlacesCandidate>>(emptyList())
    val placesCandidates: StateFlow<List<PlacesCandidate>> = _placesCandidates.asStateFlow()

    private val _sourceStatuses = MutableStateFlow<List<SourceQueryStatus>>(emptyList())
    val sourceStatuses: StateFlow<List<SourceQueryStatus>> = _sourceStatuses.asStateFlow()

    private val _isSearchingPlaces = MutableStateFlow(false)
    val isSearchingPlaces: StateFlow<Boolean> = _isSearchingPlaces.asStateFlow()

    private val _categoryFilter = MutableStateFlow<CscnCategory?>(null)
    val categoryFilter: StateFlow<CscnCategory?> = _categoryFilter.asStateFlow()

    private val _sourceFilter = MutableStateFlow<String>("ALL") // ALL, LOCAL, PLACES
    val sourceFilter: StateFlow<String> = _sourceFilter.asStateFlow()

    private val _cscnMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val cscnMessage: SharedFlow<String> = _cscnMessage.asSharedFlow()

    /**
     * Live evaluated local target dossiers combining SurveyFeatures, user overrides in Room,
     * source shapes, facility profile, and Circular 23/2019 & 18/2023 compliance rules.
     */
    val localDossiers: StateFlow<List<CscnTargetDossier>> = combine(
        profile,
        activeProject,
        projectFeatures,
        sourceShapes,
        targetStates
    ) { prof, proj, feats, srcShapes, savedStates ->
        if (prof == null) return@combine emptyList()
        val stateByFeature = savedStates.associateBy { it.featureId }
        val customThresholds = proj?.demoMetadata?.thresholdsM ?: emptyMap()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        // Include features with role TARGET or NONE (local survey features), excluding SOURCE/REFERENCE
        val candidateFeatures = feats.filter { it.role != FeatureRole.SOURCE && it.role != FeatureRole.REFERENCE }

        candidateFeatures.mapNotNull { f ->
            val saved = stateByFeature[f.id]
            val category = saved?.let { CscnCategory.fromKey(it.categoryKey) }
                ?: CscnCategory.fromKey(f.category)

            val shapes = if (saved != null && saved.shapesJson.isNotBlank() && saved.shapesJson != "[]") {
                saved.decodeShapes()
            } else {
                listOf(
                    CscnMeasuredShape(
                        id = f.id,
                        roleLabel = if (category == CscnCategory.LIVESTOCK_FARM) {
                            "Chuồng nuôi / Khu chất thải đối tượng"
                        } else {
                            "Tường rào / Ranh giới đối tượng"
                        },
                        geometry = f.geometry,
                        sourceType = GeometrySourceType.fromKey(f.verificationSource),
                        verificationDate = f.verificationDate ?: today,
                        recordCode = f.recordCode ?: f.featureCode
                    )
                )
            }

            val isPointOnly = shapes.all { it.geometry is GeoGeometry.Point }
            val dossier = CscnTargetDossier(
                featureId = f.id,
                name = f.name,
                address = saved?.address?.ifBlank { null }
                    ?: (f.properties["address"]?.toString() ?: ""),
                category = category,
                isPointOnly = isPointOnly,
                shapes = shapes,
                sourceType = saved?.let { GeometrySourceType.fromKey(it.sourceTypeKey) }
                    ?: GeometrySourceType.fromKey(f.verificationSource),
                verificationDate = saved?.verificationDate ?: f.verificationDate ?: today,
                recordCode = saved?.recordCode ?: f.recordCode ?: f.featureCode,
                boundaryConfirmed = saved?.boundaryConfirmed ?: f.boundaryConfirmed,
                waterCommunityConfirmed = saved?.waterCommunityConfirmed
                    ?: (f.properties["waterCommunityConfirmed"] == true),
                livestockActiveConfirmed = saved?.livestockActiveConfirmed
                    ?: (f.properties["livestockActiveConfirmed"] == true || f.role == FeatureRole.TARGET),
                ownershipStatus = saved?.let { OwnershipStatus.fromKey(it.ownershipStatusKey) }
                    ?: OwnershipStatus.fromKey(f.ownerStatus),
                targetOwnerCode = saved?.targetOwnerCode ?: f.ownerId ?: "",
                fieldNotes = saved?.fieldNotes ?: f.notes ?: "",
                includedInDossier = saved?.includedInDossier ?: true,
                linkedPlaceId = saved?.linkedPlaceId
            )

            val evaluated = CscnComplianceEngine.evaluateTarget(
                facility = prof,
                sourceShapes = srcShapes,
                target = dossier,
                customThresholdsM = customThresholds
            )

            // Keep targets within search radius OR already included in dossier (marked outsideNewSearchRadius)
            val withinSearch = prof.center == null || evaluated.searchDistanceFromCenterM <= prof.searchRadiusM.toDouble()
            if (withinSearch || (saved != null && saved.includedInDossier)) {
                evaluated
            } else {
                null
            }
        }.sortedBy { it.searchDistanceFromCenterM }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun bindProject(projectId: String) {
        if (_projectId.value != projectId) {
            _projectId.value = projectId
            _placesCandidates.value = emptyList()
            _sourceStatuses.value = emptyList()
        }
    }

    fun setStep(step: CscnStep) {
        _currentStep.value = step
    }

    fun setCategoryFilter(category: CscnCategory?) {
        _categoryFilter.value = category
    }

    fun setSourceFilter(filter: String) {
        _sourceFilter.value = filter
    }

    fun updateProfile(transform: (CscnFacilityProfile) -> CscnFacilityProfile) {
        val current = profile.value ?: return
        val updated = transform(current)
        viewModelScope.launch {
            repository.saveCscnProfile(updated)
        }
    }

    fun parseGoogleMapsUrl(urlInput: String) {
        val result = GoogleMapsUrlParser.parse(urlInput)
        _urlParseFeedback.value = result
        if (result is GoogleMapsUrlParser.ParseResult.PinPoint) {
            updateProfile { it.copy(center = result.point, centerConfirmed = false) }
        }
    }

    fun clearUrlFeedback() {
        _urlParseFeedback.value = null
    }

    fun confirmFacilityCenter(lat: Double, lng: Double) {
        val pt = GeoPoint(lat, lng)
        if (!pt.isValidWgs84()) {
            _cscnMessage.tryEmit("Tọa độ ngoài phạm vi WGS84.")
            return
        }
        updateProfile { it.copy(center = pt, centerConfirmed = true) }
        _cscnMessage.tryEmit("Đã xác nhận tâm cơ sở (${GeodesicCalculator.formatDecimalCoord(lat)}, ${GeodesicCalculator.formatDecimalCoord(lng)}).")
    }

    fun addSourceShape(
        roleLabel: String,
        geometry: GeoGeometry,
        sourceType: GeometrySourceType,
        verificationDate: String,
        recordCode: String
    ) {
        val pid = _projectId.value ?: return
        viewModelScope.launch {
            repository.saveCscnSourceShape(
                pid,
                CscnMeasuredShape(
                    id = "src_${UUID.randomUUID().toString().take(8)}",
                    roleLabel = roleLabel.ifBlank { "Chuồng nuôi / Khu chứa chất thải" },
                    geometry = geometry,
                    sourceType = sourceType,
                    verificationDate = verificationDate,
                    recordCode = recordCode
                )
            )
            _cscnMessage.tryEmit("Đã thêm hình đo chuồng nuôi / khu chất thải cơ sở.")
        }
    }

    fun deleteSourceShape(shapeId: String) {
        viewModelScope.launch {
            repository.deleteCscnSourceShape(shapeId)
        }
    }

    fun updateTargetDossier(dossier: CscnTargetDossier) {
        val pid = _projectId.value ?: return
        viewModelScope.launch {
            repository.saveCscnTargetDossier(pid, dossier)
        }
    }

    fun addShapeToTarget(
        dossier: CscnTargetDossier,
        roleLabel: String,
        geometry: GeoGeometry,
        sourceType: GeometrySourceType,
        verificationDate: String,
        recordCode: String
    ) {
        val newShape = CscnMeasuredShape(
            id = "shp_${UUID.randomUUID().toString().take(8)}",
            roleLabel = roleLabel.ifBlank { "Tường rào / Ranh giới" },
            geometry = geometry,
            sourceType = sourceType,
            verificationDate = verificationDate,
            recordCode = recordCode
        )
        val updated = dossier.copy(
            shapes = dossier.shapes + newShape,
            sourceType = sourceType,
            verificationDate = verificationDate,
            recordCode = recordCode,
            boundaryConfirmed = sourceType != GeometrySourceType.PERMITTED_MAP_ESTIMATE &&
                geometry !is GeoGeometry.Point
        )
        updateTargetDossier(updated)
        _cscnMessage.tryEmit("Đã thêm hình ranh đo cho \"${dossier.name}\".")
    }

    fun removeShapeFromTarget(dossier: CscnTargetDossier, shapeId: String) {
        val remaining = dossier.shapes.filterNot { it.id == shapeId }
        updateTargetDossier(dossier.copy(shapes = remaining))
    }

    fun createNewLocalTargetFromField(
        name: String,
        address: String,
        category: CscnCategory,
        geometry: GeoGeometry,
        sourceType: GeometrySourceType,
        verificationDate: String,
        recordCode: String,
        linkedPlaceId: String? = null
    ) {
        val pid = _projectId.value ?: return
        val featId = "tgt_${UUID.randomUUID().toString().take(8)}"
        val feature = SurveyFeature(
            id = featId,
            projectId = pid,
            layerId = "doi_tuong_xung_quanh",
            featureCode = recordCode.ifBlank { featId.uppercase() },
            name = name.trim().ifEmpty { category.labelVi },
            role = FeatureRole.TARGET,
            category = category.key,
            geometry = geometry,
            properties = mapOf("address" to address),
            boundaryConfirmed = sourceType != GeometrySourceType.PERMITTED_MAP_ESTIMATE &&
                geometry !is GeoGeometry.Point,
            verificationSource = sourceType.key,
            verificationDate = verificationDate,
            recordCode = recordCode
        )
        viewModelScope.launch {
            repository.saveFeature(feature)
            if (linkedPlaceId != null) {
                val shape = CscnMeasuredShape(
                    id = featId,
                    roleLabel = "Đo hiện trường / Hồ sơ đối chiếu",
                    geometry = geometry,
                    sourceType = sourceType,
                    verificationDate = verificationDate,
                    recordCode = recordCode
                )
                repository.saveCscnTargetDossier(
                    pid,
                    CscnTargetDossier(
                        featureId = featId,
                        name = feature.name,
                        address = address,
                        category = category,
                        isPointOnly = geometry is GeoGeometry.Point,
                        shapes = listOf(shape),
                        sourceType = sourceType,
                        verificationDate = verificationDate,
                        recordCode = recordCode,
                        boundaryConfirmed = feature.boundaryConfirmed,
                        includedInDossier = true,
                        linkedPlaceId = linkedPlaceId
                    )
                )
            }
            _cscnMessage.tryEmit("Đã lập hồ sơ đối tượng \"${feature.name}\" từ dữ liệu đo độc lập.")
        }
    }

    fun linkPlaceToLocalTarget(place: PlacesCandidate, target: CscnTargetDossier) {
        updateTargetDossier(target.copy(linkedPlaceId = place.placeId))
        _placesCandidates.value = _placesCandidates.value.map {
            if (it.placeId == place.placeId) it.copy(matchedLocalFeatureId = target.featureId) else it
        }
        _cscnMessage.tryEmit("Đã đối chiếu \"${place.name}\" với hồ sơ cục bộ \"${target.name}\".")
    }

    fun runLocalSearchOnly() {
        val prof = profile.value
        if (prof?.center == null) {
            _cscnMessage.tryEmit("Vui lòng xác định tọa độ cơ sở ở bước 1 trước khi tìm xung quanh.")
            return
        }
        val localCount = localDossiers.value.count { !it.outsideNewSearchRadius }
        val statusMsg = if (localCount == 0) {
            "Chưa tìm thấy trên nguồn dữ liệu đã chọn. Cần rà soát hồ sơ và hiện trường."
        } else {
            "Đã tra cứu $localCount đối tượng cục bộ trong bán kính ${prof.searchRadiusM} m."
        }
        _sourceStatuses.value = listOf(
            SourceQueryStatus(
                sourceName = "Dữ liệu cục bộ (GeoJSON / Khảo sát)",
                stateLabel = statusMsg
            )
        )
    }

    fun runOnlinePlacesSearch() {
        val prof = profile.value
        val center = prof?.center
        if (center == null) {
            _cscnMessage.tryEmit("Vui lòng xác định tọa độ cơ sở trước khi truy vấn Google Places.")
            return
        }
        viewModelScope.launch {
            _isSearchingPlaces.value = true
            val response = placesService.searchSurroundings(center, prof.searchRadiusM)
            _placesCandidates.value = response.candidates
            val localStatus = SourceQueryStatus(
                sourceName = "Dữ liệu cục bộ",
                stateLabel = "Tìm thấy ${localDossiers.value.count { !it.outsideNewSearchRadius }} đối tượng trong bán kính ${prof.searchRadiusM} m."
            )
            _sourceStatuses.value = listOf(localStatus) + response.statuses
            _isSearchingPlaces.value = false
        }
    }

    fun exportCsvToUri(uri: Uri) {
        val prof = profile.value ?: return
        val proj = activeProject.value
        val list = localDossiers.value
        viewModelScope.launch {
            val csv = withContext(Dispatchers.Default) {
                CsvExporter.exportCscnResults(
                    facility = prof,
                    targets = list,
                    isSampleProject = proj?.isSample == true
                )
            }
            val writeRes = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("Không thể ghi tệp CSV.")
                }
            }
            writeRes.onSuccess {
                _cscnMessage.tryEmit("Đã xuất bảng kết quả CSV (UTF-8 BOM) thành công.")
            }.onFailure {
                _cscnMessage.tryEmit("Lỗi xuất CSV: ${it.message}")
            }
        }
    }
}
