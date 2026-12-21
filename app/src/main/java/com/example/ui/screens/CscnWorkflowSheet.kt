package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.cscn.CscnComplianceEngine
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.GoogleMapsUrlParser
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnStep
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.FacilityScale
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.GeometryType
import com.example.domain.model.OwnershipStatus
import com.example.domain.model.PlacesCandidate
import com.example.ui.components.ComplianceStatusBadge
import com.example.ui.components.CoordinateReadoutCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SurveyStatusColors
import com.example.ui.viewmodel.CscnViewModel
import com.example.ui.viewmodel.SurveyViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CscnWorkflowScreen(
    surveyViewModel: SurveyViewModel,
    cscnViewModel: CscnViewModel,
    onClose: () -> Unit,
    onRequestMapPickForCenter: () -> Unit,
    onRequestDrawSourceShape: (GeometryType, GeometrySourceType, String, String, String) -> Unit,
    onRequestDrawTargetShape: (CscnTargetDossier, GeometryType, GeometrySourceType, String, String, String) -> Unit,
    onRequestDrawNewTargetFromPlace: (PlacesCandidate, CscnCategory, GeometryType, GeometrySourceType, String, String) -> Unit,
    onFocusMeasurementOnMap: (CscnTargetDossier) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    val activeProject by surveyViewModel.activeProject.collectAsStateWithLifecycle()
    val step by cscnViewModel.currentStep.collectAsStateWithLifecycle()
    val profile by cscnViewModel.profile.collectAsStateWithLifecycle()
    val sourceShapes by cscnViewModel.sourceShapes.collectAsStateWithLifecycle()
    val dossiers by cscnViewModel.localDossiers.collectAsStateWithLifecycle()
    val placesCandidates by cscnViewModel.placesCandidates.collectAsStateWithLifecycle()
    val sourceStatuses by cscnViewModel.sourceStatuses.collectAsStateWithLifecycle()
    val isSearchingPlaces by cscnViewModel.isSearchingPlaces.collectAsStateWithLifecycle()
    val urlFeedback by cscnViewModel.urlParseFeedback.collectAsStateWithLifecycle()
    val categoryFilter by cscnViewModel.categoryFilter.collectAsStateWithLifecycle()
    val sourceFilter by cscnViewModel.sourceFilter.collectAsStateWithLifecycle()

    var showPlacesMapDialog by remember { mutableStateOf(false) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            cscnViewModel.exportCsvToUri(uri)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Xác định xung quanh CSCN", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = activeProject?.name ?: "Khảo sát",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("cscn_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = step.index,
                edgePadding = 12.dp
            ) {
                CscnStep.entries.forEach { s ->
                    Tab(
                        selected = step == s,
                        onClick = { cscnViewModel.setStep(s) },
                        text = { Text(s.titleVi, maxLines = 1) },
                        modifier = Modifier.testTag("cscn_tab_${s.index}")
                    )
                }
            }

            if (activeProject?.isSample == true) {
                Surface(
                    color = SurveyStatusColors.CheckContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ngưỡng minh họa (dữ liệu mẫu giả lập) • ${CscnComplianceEngine.CIRCULAR_REFERENCE_LABEL}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SurveyStatusColors.CheckText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            val currentProfile = profile ?: CscnFacilityProfile(projectId = activeProject?.id ?: "")

            when (step) {
                CscnStep.LOCATE_FACILITY -> {
                    Step1LocateFacility(
                        profile = currentProfile,
                        sourceShapes = sourceShapes,
                        urlFeedback = urlFeedback,
                        surveyViewModel = surveyViewModel,
                        cscnViewModel = cscnViewModel,
                        onRequestMapPick = onRequestMapPickForCenter,
                        onRequestDrawSourceShape = onRequestDrawSourceShape,
                        onNextStep = { cscnViewModel.setStep(CscnStep.SEARCH_SURROUNDINGS) }
                    )
                }
                CscnStep.SEARCH_SURROUNDINGS -> {
                    Step2SearchSurroundings(
                        profile = currentProfile,
                        localDossiers = dossiers,
                        placesCandidates = placesCandidates,
                        sourceStatuses = sourceStatuses,
                        isSearching = isSearchingPlaces,
                        categoryFilter = categoryFilter,
                        sourceFilter = sourceFilter,
                        cscnViewModel = cscnViewModel,
                        onOpenPlacesMap = { showPlacesMapDialog = true },
                        onCreateFromPlace = onRequestDrawNewTargetFromPlace,
                        onNextStep = { cscnViewModel.setStep(CscnStep.VERIFY_AND_MEASURE) }
                    )
                }
                CscnStep.VERIFY_AND_MEASURE -> {
                    Step3VerifyAndMeasure(
                        profile = currentProfile,
                        dossiers = dossiers,
                        isSampleProject = activeProject?.isSample == true,
                        cscnViewModel = cscnViewModel,
                        onRequestDrawTargetShape = onRequestDrawTargetShape,
                        onFocusOnMap = onFocusMeasurementOnMap,
                        onNextStep = { cscnViewModel.setStep(CscnStep.RESULTS_AND_EXPORT) }
                    )
                }
                CscnStep.RESULTS_AND_EXPORT -> {
                    Step4ResultsAndExport(
                        profile = currentProfile,
                        dossiers = dossiers,
                        isSampleProject = activeProject?.isSample == true,
                        onFocusOnMap = onFocusMeasurementOnMap,
                        onExportCsv = {
                            val fname = "ket_qua_cscn_${System.currentTimeMillis() % 100000}.csv"
                            exportCsvLauncher.launch(fname)
                        }
                    )
                }
            }
        }
    }

    if (showPlacesMapDialog && profile?.center != null) {
        PlacesGoogleMapDialog(
            center = profile!!.center!!,
            candidates = placesCandidates,
            onDismiss = { showPlacesMapDialog = false }
        )
    }
}

@Composable
private fun Step1LocateFacility(
    profile: CscnFacilityProfile,
    sourceShapes: List<com.example.domain.model.CscnMeasuredShape>,
    urlFeedback: GoogleMapsUrlParser.ParseResult?,
    surveyViewModel: SurveyViewModel,
    cscnViewModel: CscnViewModel,
    onRequestMapPick: () -> Unit,
    onRequestDrawSourceShape: (GeometryType, GeometrySourceType, String, String, String) -> Unit,
    onNextStep: () -> Unit
) {
    val context = LocalContext.current
    var name by remember(profile.projectId, profile.facilityName) { mutableStateOf(profile.facilityName) }
    var address by remember(profile.projectId, profile.address) { mutableStateOf(profile.address) }
    var ownerCode by remember(profile.projectId, profile.ownerCode) { mutableStateOf(profile.ownerCode) }
    var surveyDate by remember(profile.projectId, profile.surveyDate) { mutableStateOf(profile.surveyDate) }
    var latText by remember(profile.center) { mutableStateOf(profile.center?.lat?.toString() ?: "") }
    var lngText by remember(profile.center) { mutableStateOf(profile.center?.lng?.toString() ?: "") }
    var urlText by remember { mutableStateOf("") }
    var coordError by remember { mutableStateOf<String?>(null) }
    var showAddSourceDialog by remember { mutableStateOf(false) }

    val gpsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            surveyViewModel.requestSingleLocationUpdate { fix ->
                latText = fix.point.lat.toString()
                lngText = fix.point.lng.toString()
                cscnViewModel.confirmFacilityCenter(fix.point.lat, fix.point.lng)
            }
        } else {
            surveyViewModel.onLocationPermissionResult(false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Thông tin cơ sở chăn nuôi (CSCN)", style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                cscnViewModel.updateProfile { p -> p.copy(facilityName = it) }
            },
            label = { Text("Tên cơ sở") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = {
                address = it
                cscnViewModel.updateProfile { p -> p.copy(address = it) }
            },
            label = { Text("Địa chỉ") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Quy mô chăn nuôi", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FacilityScale.entries.forEach { scale ->
                FilterChip(
                    selected = profile.scale == scale,
                    onClick = { cscnViewModel.updateProfile { p -> p.copy(scale = scale) } },
                    label = { Text(scale.labelVi) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = ownerCode,
                onValueChange = {
                    ownerCode = it
                    cscnViewModel.updateProfile { p -> p.copy(ownerCode = it) }
                },
                label = { Text("Mã chủ cơ sở") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = surveyDate,
                onValueChange = {
                    surveyDate = it
                    cscnViewModel.updateProfile { p -> p.copy(surveyDate = it) }
                },
                label = { Text("Ngày khảo sát") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider()
        Text("Định vị tọa độ tâm (WGS84)", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = latText,
                onValueChange = { latText = it; coordError = null },
                label = { Text("Vĩ độ") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cscn_lat_input")
            )
            OutlinedTextField(
                value = lngText,
                onValueChange = { lngText = it; coordError = null },
                label = { Text("Kinh độ") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cscn_lng_input")
            )
        }

        coordError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onRequestMapPick,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Chạm bản đồ")
            }
            OutlinedButton(
                onClick = {
                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (fine || coarse) {
                        surveyViewModel.requestSingleLocationUpdate { fix ->
                            latText = fix.point.lat.toString()
                            lngText = fix.point.lng.toString()
                            cscnViewModel.confirmFacilityCenter(fix.point.lat, fix.point.lng)
                        }
                    } else {
                        gpsLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dùng GPS")
            }
        }

        // Paste Google Maps URL (strictly offline parsing)
        OutlinedTextField(
            value = urlText,
            onValueChange = { urlText = it },
            label = { Text("Dán liên kết Google Maps (không tự gửi mạng)") },
            trailingIcon = {
                TextButton(onClick = { cscnViewModel.parseGoogleMapsUrl(urlText) }) {
                    Text("Tách")
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gmaps_url_input")
        )

        urlFeedback?.let { fb ->
            Surface(
                color = when (fb) {
                    is GoogleMapsUrlParser.ParseResult.PinPoint -> SurveyStatusColors.PassContainer
                    else -> SurveyStatusColors.CheckContainer
                },
                shape = MaterialTheme.shapes.small
            ) {
                val msg = when (fb) {
                    is GoogleMapsUrlParser.ParseResult.PinPoint ->
                        "Đã tách điểm ghim (${fb.extractedFrom}): ${fb.point.lat}, ${fb.point.lng}. Bấm Xác nhận tâm để dùng."
                    is GoogleMapsUrlParser.ParseResult.ViewportCenterOnly -> fb.guidanceVi
                    is GoogleMapsUrlParser.ParseResult.ShortLinkUnresolved -> fb.guidanceVi
                    is GoogleMapsUrlParser.ParseResult.Invalid -> fb.reasonVi
                }
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
            }
        }

        Button(
            onClick = {
                val lat = latText.trim().toDoubleOrNull()
                val lng = lngText.trim().toDoubleOrNull()
                if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    coordError = "Vĩ độ [-90, 90] và Kinh độ [-180, 180] không hợp lệ."
                } else {
                    cscnViewModel.confirmFacilityCenter(lat, lng)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_facility_center_button")
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Xác nhận tâm & Vẽ vòng tham chiếu 50 / 400 / 500 m")
        }

        profile.center?.let { ctr ->
            CoordinateReadoutCard(
                point = ctr,
                title = if (profile.centerConfirmed) {
                    "Tâm đã xác nhận • Vòng tham chiếu từ tâm: 50 m, 400 m, 500 m"
                } else {
                    "Điểm vừa nhập (chờ xác nhận)"
                }
            )
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Chuồng nuôi / Khu chứa chất thải cơ sở (${sourceShapes.size})", style = MaterialTheme.typography.titleSmall)
            FilledTonalButton(onClick = { showAddSourceDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Thêm hình")
            }
        }
        sourceShapes.forEach { shape ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shape.roleLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${shape.geometry.type.displayVi} • ${shape.sourceType.labelVi} • ${shape.recordCode}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { cscnViewModel.deleteSourceShape(shape.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa hình cơ sở", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Button(
            onClick = onNextStep,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Tiếp tục: Tìm đối tượng xung quanh")
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showAddSourceDialog) {
        val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        AddShapeMethodDialog(
            title = "Thêm chuồng nuôi / khu chất thải cơ sở",
            defaultLabel = "Chuồng nuôi / Khu chất thải",
            defaultDate = today,
            onDismiss = { showAddSourceDialog = false },
            onDrawOnMap = { gType, srcType, label, date, recCode ->
                showAddSourceDialog = false
                onRequestDrawSourceShape(gType, srcType, label, date, recCode)
            }
        )
    }
}

@Composable
private fun Step2SearchSurroundings(
    profile: CscnFacilityProfile,
    localDossiers: List<CscnTargetDossier>,
    placesCandidates: List<PlacesCandidate>,
    sourceStatuses: List<com.example.domain.model.SourceQueryStatus>,
    isSearching: Boolean,
    categoryFilter: CscnCategory?,
    sourceFilter: String,
    cscnViewModel: CscnViewModel,
    onOpenPlacesMap: () -> Unit,
    onCreateFromPlace: (PlacesCandidate, CscnCategory, GeometryType, GeometrySourceType, String, String) -> Unit,
    onNextStep: () -> Unit
) {
    val context = LocalContext.current
    var placeToConvert by remember { mutableStateOf<PlacesCandidate?>(null) }
    var placeToLink by remember { mutableStateOf<PlacesCandidate?>(null) }

    val filteredLocal = remember(localDossiers, categoryFilter, sourceFilter) {
        if (sourceFilter == "PLACES") emptyList()
        else localDossiers.filter { categoryFilter == null || it.category == categoryFilter }
    }
    val filteredPlaces = remember(placesCandidates, sourceFilter) {
        if (sourceFilter == "LOCAL") emptyList() else placesCandidates
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Bán kính phạm vi tra cứu", style = MaterialTheme.typography.titleMedium)
            Text(
                "Lưu ý: Bán kính này chỉ dùng để tìm đối tượng (không thay thế ngưỡng khoảng cách quy định 50/400/500 m).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1000, 1500, 3000, 5000).forEach { r ->
                    FilterChip(
                        selected = profile.searchRadiusM == r,
                        onClick = { cscnViewModel.updateProfile { p -> p.copy(searchRadiusM = r) } },
                        label = { Text("${String.format("%,d", r).replace(',', '.')} m") }
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { cscnViewModel.runLocalSearchOnly() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_local_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tìm cục bộ")
                }
                OutlinedButton(
                    onClick = { cscnViewModel.runOnlinePlacesSearch() },
                    enabled = !isSearching,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_places_button")
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tìm Google Places")
                }
            }
            if (isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }

        // Per-source query status
        if (sourceStatuses.isNotEmpty()) {
            items(sourceStatuses) { st ->
                Surface(
                    color = when {
                        st.isError -> MaterialTheme.colorScheme.errorContainer
                        st.isLimited -> SurveyStatusColors.CheckContainer
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(st.sourceName, style = MaterialTheme.typography.labelLarge)
                        Text(st.stateLabel, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Filters by Source & Category
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = sourceFilter == "ALL", onClick = { cscnViewModel.setSourceFilter("ALL") }, label = { Text("Mọi nguồn") })
                FilterChip(selected = sourceFilter == "LOCAL", onClick = { cscnViewModel.setSourceFilter("LOCAL") }, label = { Text("Cục bộ (${localDossiers.size})") })
                FilterChip(selected = sourceFilter == "PLACES", onClick = { cscnViewModel.setSourceFilter("PLACES") }, label = { Text("Google Places (${placesCandidates.size})") })
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = categoryFilter == null, onClick = { cscnViewModel.setCategoryFilter(null) }, label = { Text("Mọi nhóm") })
                CscnCategory.entries.filter { it != CscnCategory.OTHER }.forEach { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { cscnViewModel.setCategoryFilter(if (categoryFilter == cat) null else cat) },
                        label = { Text(cat.labelVi) }
                    )
                }
            }
        }

        if (filteredLocal.isEmpty() && filteredPlaces.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Chưa tìm thấy trên nguồn dữ liệu đã chọn. Cần rà soát hồ sơ và hiện trường.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Local search results
        items(filteredLocal, key = { "local_${it.featureId}" }) { d ->
            val firstPt = d.shapes.firstOrNull()?.geometry?.allPoints()?.firstOrNull()
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(d.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${String.format(Locale.US, "%.1f", d.searchDistanceFromCenterM)} m", style = MonoMetricStyle)
                    }
                    Text("${d.category.labelVi} • ${d.sourceType.labelVi}", style = MaterialTheme.typography.bodySmall)
                    if (d.address.isNotBlank()) {
                        Text("Địa chỉ: ${d.address}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ComplianceStatusBadge(d.complianceStatus)
                        if (d.outsideNewSearchRadius) {
                            StatusPill("Ngoài phạm vi tra cứu mới", SurveyStatusColors.CheckContainer, SurveyStatusColors.CheckText)
                        }
                    }
                    if (firstPt != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${firstPt.lat},${firstPt.lng}")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mở trên Google Maps")
                            }
                        }
                    }
                }
            }
        }

        // Google Places suggestions (strictly marked Cần xác minh, never copied directly to dossier geometry)
        if (filteredPlaces.isNotEmpty()) {
            item {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gợi ý Google Places (Powered by Google)", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = onOpenPlacesMap) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bản đồ Places SDK")
                    }
                }
            }
            items(filteredPlaces, key = { "place_${it.placeId}" }) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            StatusPill("Cần xác minh", SurveyStatusColors.CheckContainer, SurveyStatusColors.CheckText)
                        }
                        Text("Loại: ${p.types.take(3).joinToString().ifBlank { "N/A" }} • Nguồn: ${p.querySource}", style = MaterialTheme.typography.bodySmall)
                        p.address?.let { Text("Địa chỉ: $it", style = MaterialTheme.typography.bodySmall) }
                        Text(
                            "Ghim: ${GeodesicCalculator.formatDecimalCoord(p.pinPoint.lat)}, ${GeodesicCalculator.formatDecimalCoord(p.pinPoint.lng)}" +
                                (p.distanceMeters?.let { " (~${String.format(Locale.US, "%.0f", it)} m)" } ?: ""),
                            style = MonoCoordinateStyle
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(onClick = {
                                val uri = Uri.parse(
                                    "https://www.google.com/maps/search/?api=1&query=${p.pinPoint.lat},${p.pinPoint.lng}&query_place_id=${Uri.encode(p.placeId)}"
                                )
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mở trên Google Maps")
                            }
                            if (localDossiers.isNotEmpty()) {
                                OutlinedButton(onClick = { placeToLink = p }) {
                                    Text("Đối chiếu hồ sơ")
                                }
                            }
                            FilledTonalButton(onClick = { placeToConvert = p }) {
                                Text("Lập hồ sơ đo độc lập")
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onNextStep,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tiếp tục: Xác minh, đo và đối chiếu (${localDossiers.size})")
            }
        }
    }

    placeToConvert?.let { p ->
        CreateTargetFromFieldDialog(
            candidate = p,
            onDismiss = { placeToConvert = null },
            onDraw = { cat, gType, srcType, date, recCode ->
                placeToConvert = null
                onCreateFromPlace(p, cat, gType, srcType, date, recCode)
            }
        )
    }

    placeToLink?.let { p ->
        AlertDialog(
            onDismissRequest = { placeToLink = null },
            title = { Text("Đối chiếu với hồ sơ cục bộ") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Chọn hồ sơ cục bộ tương ứng với \"${p.name}\" (Place ID: ${p.placeId}):", style = MaterialTheme.typography.bodySmall)
                    localDossiers.forEach { d ->
                        OutlinedButton(
                            onClick = {
                                cscnViewModel.linkPlaceToLocalTarget(p, d)
                                placeToLink = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${d.name} (${d.featureId})")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { placeToLink = null }) { Text("Đóng") } }
        )
    }
}

@Composable
private fun Step3VerifyAndMeasure(
    profile: CscnFacilityProfile,
    dossiers: List<CscnTargetDossier>,
    isSampleProject: Boolean,
    cscnViewModel: CscnViewModel,
    onRequestDrawTargetShape: (CscnTargetDossier, GeometryType, GeometrySourceType, String, String, String) -> Unit,
    onFocusOnMap: (CscnTargetDossier) -> Unit,
    onNextStep: () -> Unit
) {
    var targetForNewShape by remember { mutableStateOf<CscnTargetDossier?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isSampleProject) "Ngưỡng minh họa • ${CscnComplianceEngine.CIRCULAR_REFERENCE_LABEL}"
                        else CscnComplianceEngine.CIRCULAR_REFERENCE_LABEL,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (profile.scale != FacilityScale.LARGE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Áp dụng bộ quy tắc Quy mô lớn (50/400/500 m) để đối chiếu",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = profile.applyLargeScaleRulesWhenOther,
                                onCheckedChange = { enabled ->
                                    cscnViewModel.updateProfile { p -> p.copy(applyLargeScaleRulesWhenOther = enabled) }
                                }
                            )
                        }
                    }

                    var tolDraft by remember(profile.toleranceM) {
                        mutableStateOf(if (profile.toleranceM == 0.0) "" else profile.toleranceM.toString())
                    }
                    OutlinedTextField(
                        value = tolDraft,
                        onValueChange = {
                            tolDraft = it
                            val v = it.toDoubleOrNull() ?: 0.0
                            cscnViewModel.updateProfile { p -> p.copy(toleranceM = v.coerceAtLeast(0.0)) }
                        },
                        label = { Text("Dải sai số quanh ngưỡng ± (m, tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    var notesDraft by remember(profile.fieldIsolationNotes) { mutableStateOf(profile.fieldIsolationNotes) }
                    OutlinedTextField(
                        value = notesDraft,
                        onValueChange = {
                            notesDraft = it
                            cscnViewModel.updateProfile { p -> p.copy(fieldIsolationNotes = it) }
                        },
                        label = { Text("Ghi chú cách ly tự nhiên (độ dốc, đồi núi, rừng cây, hàng rào sinh học)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(dossiers, key = { it.featureId }) { d ->
            TargetVerificationCard(
                dossier = d,
                onUpdate = { updated -> cscnViewModel.updateTargetDossier(updated) },
                onAddShape = { targetForNewShape = d },
                onDeleteShape = { shapeId -> cscnViewModel.removeShapeFromTarget(d, shapeId) },
                onFocusMap = { onFocusOnMap(d) }
            )
        }

        item {
            Button(
                onClick = onNextStep,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Xem bảng kết quả & Xuất CSV")
            }
        }
    }

    targetForNewShape?.let { d ->
        val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        AddShapeMethodDialog(
            title = "Thêm hình đo cho ${d.name}",
            defaultLabel = if (d.category == CscnCategory.LIVESTOCK_FARM) {
                "Chuồng nuôi / Khu chất thải đối tượng"
            } else {
                "Tường rào / Ranh giới"
            },
            defaultDate = today,
            onDismiss = { targetForNewShape = null },
            onDrawOnMap = { gType, srcType, label, date, recCode ->
                targetForNewShape = null
                onRequestDrawTargetShape(d, gType, srcType, label, date, recCode)
            }
        )
    }
}

@Composable
private fun TargetVerificationCard(
    dossier: CscnTargetDossier,
    onUpdate: (CscnTargetDossier) -> Unit,
    onAddShape: () -> Unit,
    onDeleteShape: (String) -> Unit,
    onFocusMap: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(dossier.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Mã: ${dossier.featureId} • ${dossier.category.groupLabelVi}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ComplianceStatusBadge(dossier.complianceStatus)
            }

            // Distance & Method summary
            dossier.measurement?.let { m ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "Khoảng cách đo: ${String.format(Locale.US, "%.2f", m.rawDistanceM)} m" +
                                (dossier.thresholdM?.let { " / Ngưỡng: ${it.toInt()} m" } ?: ""),
                            style = MonoMetricStyle,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Phương pháp: ${m.methodLabelVi}", style = MaterialTheme.typography.bodySmall)
                        Text("Diễn giải: ${dossier.statusDetailVi}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } ?: Text(dossier.statusDetailVi, style = MaterialTheme.typography.bodySmall, color = SurveyStatusColors.CheckText)

            // Category selection
            Text("Nhóm đối tượng", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CscnCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = dossier.category == cat,
                        onClick = { onUpdate(dossier.copy(category = cat)) },
                        label = { Text(cat.labelVi) }
                    )
                }
            }

            // Source type
            Text("Nguồn hình đo", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GeometrySourceType.entries.forEach { src ->
                    FilterChip(
                        selected = dossier.sourceType == src,
                        onClick = { onUpdate(dossier.copy(sourceType = src)) },
                        label = { Text(src.labelVi) }
                    )
                }
            }

            // Special rules for Community Water Source
            if (dossier.category == CscnCategory.COMMUNITY_WATER_SOURCE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdate(dossier.copy(waterCommunityConfirmed = !dossier.waterCommunityConfirmed)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = dossier.waterCommunityConfirmed,
                        onCheckedChange = { onUpdate(dossier.copy(waterCommunityConfirmed = it)) }
                    )
                    Text("Xác nhận mục đích cấp nước sinh hoạt cho cộng đồng dân cư", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Special rules for Neighboring Livestock Farm
            if (dossier.category == CscnCategory.LIVESTOCK_FARM) {
                Text(
                    "Lưu ý: Đo đến mép gần nhất của chuồng nuôi/khu chất thải bên đó (không dùng ranh giới đất chung làm mặc định).",
                    style = MaterialTheme.typography.bodySmall,
                    color = SurveyStatusColors.CheckText
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdate(dossier.copy(livestockActiveConfirmed = !dossier.livestockActiveConfirmed)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = dossier.livestockActiveConfirmed,
                        onCheckedChange = { onUpdate(dossier.copy(livestockActiveConfirmed = it)) }
                    )
                    Text("Xác nhận cơ sở lân cận đang hoạt động chăn nuôi", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OwnershipStatus.entries.forEach { own ->
                        FilterChip(
                            selected = dossier.ownershipStatus == own,
                            onClick = { onUpdate(dossier.copy(ownershipStatus = own)) },
                            label = { Text(own.labelVi) }
                        )
                    }
                }
                var tgtOwner by remember(dossier.targetOwnerCode) { mutableStateOf(dossier.targetOwnerCode) }
                OutlinedTextField(
                    value = tgtOwner,
                    onValueChange = {
                        tgtOwner = it
                        onUpdate(dossier.copy(targetOwnerCode = it))
                    },
                    label = { Text("Mã chủ cơ sở lân cận") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUpdate(dossier.copy(boundaryConfirmed = !dossier.boundaryConfirmed)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = dossier.boundaryConfirmed,
                    onCheckedChange = { onUpdate(dossier.copy(boundaryConfirmed = it)) }
                )
                Text("Xác nhận ranh giới đủ căn cứ đối chiếu", style = MaterialTheme.typography.bodySmall)
            }

            // Shapes list & add/focus actions
            Text("Hình đo đối tượng (${dossier.shapes.size})", style = MaterialTheme.typography.labelMedium)
            dossier.shapes.forEach { shp ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "• ${shp.roleLabel} (${shp.geometry.type.displayVi}, ${shp.sourceType.labelVi})",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (dossier.shapes.size > 1) {
                        IconButton(onClick = { onDeleteShape(shp.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa hình", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAddShape, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm hình ranh")
                }
                FilledTonalButton(onClick = onFocusMap, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Xem đoạn đo")
                }
            }
        }
    }
}

@Composable
private fun Step4ResultsAndExport(
    profile: CscnFacilityProfile,
    dossiers: List<CscnTargetDossier>,
    isSampleProject: Boolean,
    onFocusOnMap: (CscnTargetDossier) -> Unit,
    onExportCsv: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bảng tổng hợp kết quả khảo sát CSCN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Cơ sở: ${profile.facilityName.ifBlank { "Chưa đặt tên" }} • Bán kính tìm: ${profile.searchRadiusM} m",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (isSampleProject) {
                        Text(
                            "Nhãn: DỮ LIỆU GIẢ LẬP (sẽ gắn nhãn cảnh báo trong tệp CSV xuất).",
                            style = MaterialTheme.typography.labelSmall,
                            color = SurveyStatusColors.CheckText
                        )
                    }
                    Button(
                        onClick = onExportCsv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_csv_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Xuất CSV (UTF-8 BOM)")
                    }
                }
            }
        }

        if (dossiers.isEmpty()) {
            item {
                Text(
                    "Chưa có đối tượng nào trong hồ sơ đối chiếu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(dossiers, key = { "res_${it.featureId}" }) { d ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onFocusOnMap(d) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(d.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        ComplianceStatusBadge(d.complianceStatus)
                    }
                    Text("Nhóm: ${d.category.labelVi}", style = MaterialTheme.typography.bodySmall)
                    if (d.address.isNotBlank()) {
                        Text("Địa chỉ: ${d.address}", style = MaterialTheme.typography.bodySmall)
                    }
                    val threshStr = d.thresholdM?.let { "${it.toInt()} m" } ?: "Chưa gán"
                    val distStr = d.measurement?.let { "${String.format(Locale.US, "%.2f", it.rawDistanceM)} m" } ?: "Chưa đo"
                    Text("Ngưỡng: $threshStr • Khoảng cách: $distStr", style = MonoMetricStyle)
                    Text("Phương pháp: ${d.measurement?.methodLabelVi ?: "N/A"}", style = MaterialTheme.typography.bodySmall)
                    Text("Nguồn xác minh: ${d.sourceType.labelVi} • ${d.verificationDate}", style = MaterialTheme.typography.bodySmall)
                    Text("Chạm dòng để tập trung bản đồ vào đoạn đo.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun AddShapeMethodDialog(
    title: String,
    defaultLabel: String,
    defaultDate: String,
    onDismiss: () -> Unit,
    onDrawOnMap: (GeometryType, GeometrySourceType, String, String, String) -> Unit
) {
    var geomType by remember { mutableStateOf(GeometryType.POLYGON) }
    var srcType by remember { mutableStateOf(GeometrySourceType.FIELD_MEASURED) }
    var label by remember { mutableStateOf(defaultLabel) }
    var date by remember { mutableStateOf(defaultDate) }
    var recordCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Tên / Vai trò hình đo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Loại hình học", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = geomType == GeometryType.POLYGON, onClick = { geomType = GeometryType.POLYGON }, label = { Text("Vùng (Polygon)") })
                    FilterChip(selected = geomType == GeometryType.LINE_STRING, onClick = { geomType = GeometryType.LINE_STRING }, label = { Text("Đường (Line)") })
                }
                Text("Nguồn hình đo", style = MaterialTheme.typography.labelMedium)
                GeometrySourceType.entries.forEach { src ->
                    FilterChip(selected = srcType == src, onClick = { srcType = src }, label = { Text(src.labelVi) })
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Ngày xác minh") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = recordCode, onValueChange = { recordCode = it }, label = { Text("Mã hồ sơ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onDrawOnMap(geomType, srcType, label, date, recordCode) }) {
                Text("Vẽ trên bản đồ")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun CreateTargetFromFieldDialog(
    candidate: PlacesCandidate,
    onDismiss: () -> Unit,
    onDraw: (CscnCategory, GeometryType, GeometrySourceType, String, String) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var category by remember { mutableStateOf(CscnCategory.SCHOOL) }
    var geomType by remember { mutableStateOf(GeometryType.POLYGON) }
    var srcType by remember { mutableStateOf(GeometrySourceType.FIELD_MEASURED) }
    var date by remember { mutableStateOf(today) }
    var recordCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lập hồ sơ độc lập cho \"${candidate.name}\"") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Gợi ý Google Places chỉ dùng để tham khảo. Vui lòng tự vẽ/đo ranh giới thực địa hoặc hồ sơ có quyền sử dụng (Place ID được lưu tham chiếu).",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Nhóm đối tượng", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CscnCategory.entries.filter { it != CscnCategory.OTHER }.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.labelVi) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = geomType == GeometryType.POLYGON, onClick = { geomType = GeometryType.POLYGON }, label = { Text("Vùng ranh giới") })
                    FilterChip(selected = geomType == GeometryType.LINE_STRING, onClick = { geomType = GeometryType.LINE_STRING }, label = { Text("Đường ranh") })
                }
                GeometrySourceType.entries.forEach { src ->
                    FilterChip(selected = srcType == src, onClick = { srcType = src }, label = { Text(src.labelVi) })
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Ngày xác minh") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = recordCode, onValueChange = { recordCode = it }, label = { Text("Mã hồ sơ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onDraw(category, geomType, srcType, date, recordCode) }) {
                Text("Vẽ hình đo trên bản đồ")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
