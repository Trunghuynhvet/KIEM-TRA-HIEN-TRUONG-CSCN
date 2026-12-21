package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferences
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.model.GeoGeometry
import com.example.domain.model.GeometryType
import com.example.domain.model.SurveyFeature
import com.example.domain.model.TrackRecordingState
import com.example.ui.components.CoordinateReadoutCard
import com.example.ui.components.GeometryTypeBadge
import com.example.ui.components.MapLibreMapView
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SurveyStatusColors
import com.example.ui.viewmodel.CscnViewModel
import com.example.ui.viewmodel.DigitizingMode
import com.example.ui.viewmodel.SurveyViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    surveyViewModel: SurveyViewModel,
    cscnViewModel: CscnViewModel,
    onOpenCscnWorkflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeProject by surveyViewModel.activeProject.collectAsStateWithLifecycle()
    val layers by surveyViewModel.layers.collectAsStateWithLifecycle()
    val features by surveyViewModel.filteredFeatures.collectAsStateWithLifecycle()
    val selectedFeature by surveyViewModel.selectedFeature.collectAsStateWithLifecycle()
    val gpsFix by surveyViewModel.gpsFix.collectAsStateWithLifecycle()
    val trackSession by surveyViewModel.activeTrackSession.collectAsStateWithLifecycle()
    val trackSamples by surveyViewModel.activeTrackSamples.collectAsStateWithLifecycle()
    val digitizingMode by surveyViewModel.digitizingMode.collectAsStateWithLifecycle()
    val draftValidation by surveyViewModel.draftValidation.collectAsStateWithLifecycle()
    val mapPickLabel by surveyViewModel.mapPickModeLabel.collectAsStateWithLifecycle()
    val useOnlineBasemap by surveyViewModel.useOnlineBasemap.collectAsStateWithLifecycle()
    val onlineStyleUrl by surveyViewModel.onlineStyleUrl.collectAsStateWithLifecycle()
    val basemapError by surveyViewModel.basemapErrorMessage.collectAsStateWithLifecycle()

    val cscnProfile by cscnViewModel.profile.collectAsStateWithLifecycle()
    val cscnSourceShapes by cscnViewModel.sourceShapes.collectAsStateWithLifecycle()
    val cscnTargets by cscnViewModel.localDossiers.collectAsStateWithLifecycle()

    var showLayersSheet by remember { mutableStateOf(false) }
    var showDrawMenu by remember { mutableStateOf(false) }
    var showSaveFeatureDialog by remember { mutableStateOf(false) }
    var showManualVertexDialog by remember { mutableStateOf(false) }
    var pendingTrackStart by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        surveyViewModel.onLocationPermissionResult(granted, startTrackAfter = pendingTrackStart)
        pendingTrackStart = false
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    // Pause track recording safely when app goes to background
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        surveyViewModel.pauseTrackRecording(fromBackground = true)
    }

    Box(modifier = modifier.fillMaxSize()) {
        MapLibreMapView(
            features = features,
            selectedFeatureId = selectedFeature?.id,
            gpsFix = gpsFix,
            trackSamples = trackSamples,
            digitizingMode = digitizingMode,
            cscnProfile = cscnProfile,
            cscnSourceShapes = cscnSourceShapes,
            cscnTargets = cscnTargets,
            useOnlineBasemap = useOnlineBasemap,
            onlineStyleUrl = onlineStyleUrl,
            cameraCommands = surveyViewModel.cameraCommand,
            onMapTap = { pt -> surveyViewModel.onMapTapped(pt) },
            onFeatureTap = { f -> surveyViewModel.selectFeature(f) },
            onOnlineBasemapError = { err -> surveyViewModel.onOnlineBasemapLoadFailed(err) }
        )

        // Top floating status chips & project banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = activeProject?.name ?: "Bản đồ Khảo sát",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modeLabel = if (useOnlineBasemap) {
                            "Nền trực tuyến (${AppPreferences.DEFAULT_ONLINE_ATTRIBUTION})"
                        } else {
                            "Chỉ hiển thị lớp dữ liệu đã lưu"
                        }
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (activeProject?.isSample == true) {
                    StatusPill(
                        text = "Dữ liệu giả lập",
                        containerColor = SurveyStatusColors.CheckContainer,
                        contentColor = SurveyStatusColors.CheckText
                    )
                }
            }

            if (basemapError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = basemapError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (mapPickLabel != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    tonalElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Chạm bản đồ: $mapPickLabel",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { surveyViewModel.cancelMapPointPick() }) {
                            Text("Hủy")
                        }
                    }
                }
            }
        }

        // Right-side one-hand action buttons
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            FilledTonalIconButton(
                onClick = {
                    if (hasLocationPermission()) {
                        surveyViewModel.requestSingleLocationUpdate()
                    } else {
                        pendingTrackStart = false
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("locate_button")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Định vị GPS")
            }

            FilledTonalIconButton(
                onClick = { surveyViewModel.zoomToProjectBounds() },
                modifier = Modifier.testTag("zoom_bounds_button")
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = "Phóng về phạm vi dự án")
            }

            FilledTonalIconButton(
                onClick = { showLayersSheet = true },
                modifier = Modifier.testTag("layers_button")
            ) {
                Icon(Icons.Default.Layers, contentDescription = "Lớp dữ liệu")
            }

            Box {
                FilledTonalIconButton(
                    onClick = { showDrawMenu = true },
                    modifier = Modifier.testTag("digitize_menu_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Công cụ đo và vẽ")
                }
                DropdownMenu(
                    expanded = showDrawMenu,
                    onDismissRequest = { showDrawMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Vẽ Điểm (Point)") },
                        leadingIcon = { Icon(Icons.Default.AddLocationAlt, contentDescription = null) },
                        onClick = {
                            showDrawMenu = false
                            surveyViewModel.startDigitizing(GeometryType.POINT)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Vẽ Đường & Đo chiều dài") },
                        leadingIcon = { Icon(Icons.Default.Timeline, contentDescription = null) },
                        onClick = {
                            showDrawMenu = false
                            surveyViewModel.startDigitizing(GeometryType.LINE_STRING)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Vẽ Vùng & Đo diện tích") },
                        leadingIcon = { Icon(Icons.Default.Hexagon, contentDescription = null) },
                        onClick = {
                            showDrawMenu = false
                            surveyViewModel.startDigitizing(GeometryType.POLYGON)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Ghi tuyến GPS (tại thực địa)") },
                        leadingIcon = { Icon(Icons.Default.FiberManualRecord, contentDescription = null) },
                        onClick = {
                            showDrawMenu = false
                            if (hasLocationPermission()) {
                                surveyViewModel.startTrackRecording()
                            } else {
                                pendingTrackStart = true
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }

        // Bottom dock: Xác định xung quanh button + compact info/digitize/track card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (digitizingMode is DigitizingMode.None && trackSession == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ExtendedFloatingActionButton(
                        onClick = onOpenCscnWorkflow,
                        icon = { Icon(Icons.Default.Radar, contentDescription = null) },
                        text = { Text("Xác định xung quanh") },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("open_cscn_from_map_button")
                    )
                }
            }

            // Track recording active panel
            if (trackSession != null) {
                TrackRecordingCard(
                    stateName = trackSession!!.state,
                    sampleCount = trackSamples.size,
                    segmentCount = trackSamples.map { it.segmentIndex }.distinct().size,
                    lastSampleAccuracy = trackSamples.lastOrNull()?.accuracyMeters,
                    onPause = { surveyViewModel.pauseTrackRecording() },
                    onResume = { surveyViewModel.startTrackRecording() },
                    onFinish = { surveyViewModel.finishTrackRecording() }
                )
            }

            // Digitizing active panel
            val drawing = digitizingMode as? DigitizingMode.Drawing
            if (drawing != null) {
                DigitizingPanel(
                    mode = drawing,
                    validation = draftValidation,
                    onUndo = { surveyViewModel.undoLastVertex() },
                    onManualVertex = { showManualVertexDialog = true },
                    onSave = { showSaveFeatureDialog = true },
                    onCancel = { surveyViewModel.cancelDigitizing() }
                )
            }

            // Selected feature or GPS info bottom card
            AnimatedVisibility(visible = drawing == null && (selectedFeature != null || gpsFix != null)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        selectedFeature?.let { feat ->
                            SelectedFeatureSummary(
                                feature = feat,
                                onEdit = {
                                    if (feat.geometry is GeoGeometry.Point ||
                                        feat.geometry is GeoGeometry.LineString ||
                                        feat.geometry is GeoGeometry.Polygon
                                    ) {
                                        surveyViewModel.startDigitizing(feat.geometry.type, feat)
                                    }
                                },
                                onDelete = { surveyViewModel.deleteFeature(feat) },
                                onClose = { surveyViewModel.selectFeature(null) }
                            )
                        } ?: gpsFix?.let { fix ->
                            GpsFixBanner(fix = fix)
                        }
                    }
                }
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Lớp dữ liệu & Bộ lọc bản đồ", style = MaterialTheme.typography.titleMedium)
                val query by surveyViewModel.searchQuery.collectAsStateWithLifecycle()
                OutlinedTextField(
                    value = query,
                    onValueChange = { surveyViewModel.setSearchQuery(it) },
                    label = { Text("Lọc theo tên hoặc mã đối tượng") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (layers.isEmpty()) {
                    Text(
                        "Chưa có lớp dữ liệu nào trong dự án.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    layers.forEach { layer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { surveyViewModel.toggleLayerVisibility(layer) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(layer.name, style = MaterialTheme.typography.bodyLarge)
                                Text(layer.layerId, style = MonoCoordinateStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = layer.visible,
                                onCheckedChange = { surveyViewModel.toggleLayerVisibility(layer) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showManualVertexDialog) {
        ManualLatLngVertexDialog(
            onDismiss = { showManualVertexDialog = false },
            onAdd = { lat, lng ->
                showManualVertexDialog = false
                surveyViewModel.addManualVertex(lat, lng)
            }
        )
    }

    if (showSaveFeatureDialog && digitizingMode is DigitizingMode.Drawing) {
        val drawing = digitizingMode as DigitizingMode.Drawing
        SaveDigitizedFeatureDialog(
            initialName = drawing.featureName,
            initialCode = drawing.featureCode,
            initialLayerId = drawing.layerId,
            onDismiss = { showSaveFeatureDialog = false },
            onConfirm = { name, code, layerId, notes ->
                showSaveFeatureDialog = false
                surveyViewModel.saveDigitizedFeature(name, code, layerId, notes)
            }
        )
    }
}

@Composable
private fun GpsFixBanner(fix: com.example.domain.model.GpsFix) {
    val timeStr = remember(fix.timestampMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(fix.timestampMs))
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Vị trí GPS hiện tại ($timeStr)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    text = "±${String.format(Locale.US, "%.1f", fix.accuracyMeters)} m",
                    containerColor = if (fix.isLowAccuracy()) SurveyStatusColors.CheckContainer else SurveyStatusColors.PassContainer,
                    contentColor = if (fix.isLowAccuracy()) SurveyStatusColors.CheckText else SurveyStatusColors.PassText
                )
                if (fix.isStale()) {
                    StatusPill("Mẫu cũ", SurveyStatusColors.FailContainer, SurveyStatusColors.FailText)
                }
                if (fix.isLowAccuracy()) {
                    StatusPill("Độ chính xác thấp", SurveyStatusColors.CheckContainer, SurveyStatusColors.CheckText)
                }
            }
        }
        CoordinateReadoutCard(point = fix.point, title = "Tọa độ GPS (WGS84)")
    }
}

@Composable
private fun SelectedFeatureSummary(
    feature: SurveyFeature,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val metrics = remember(feature) { JtsGeometryEngine.validateAndMeasure(feature.geometry) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(feature.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Mã: ${feature.featureCode} • Lớp: ${feature.layerId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Đóng thẻ đối tượng")
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GeometryTypeBadge(feature.geometry.type)
            StatusPill(feature.statusLabel, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            feature.category?.let {
                StatusPill(it, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        metrics.lengthMeters?.let { len ->
            Text("Chiều dài: ${GeodesicCalculator.formatDistance(len)} (${metrics.measurementMethod})", style = MonoMetricStyle)
        }
        metrics.areaSquareMeters?.let { area ->
            Text(
                "Diện tích: ${GeodesicCalculator.formatArea(area)} • Chu vi: ${GeodesicCalculator.formatDistance(metrics.perimeterMeters ?: 0.0)}",
                style = MonoMetricStyle
            )
            Text("Phương pháp: ${metrics.measurementMethod}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (metrics.warnings.isNotEmpty()) {
            Text(metrics.warnings.first(), style = MaterialTheme.typography.bodySmall, color = SurveyStatusColors.CheckText)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (feature.geometry is GeoGeometry.Point || feature.geometry is GeoGeometry.LineString || feature.geometry is GeoGeometry.Polygon) {
                OutlinedButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sửa")
                }
            }
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Xóa")
            }
        }
    }
}

@Composable
private fun TrackRecordingCard(
    stateName: String,
    sampleCount: Int,
    segmentCount: Int,
    lastSampleAccuracy: Float?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit
) {
    val isRecording = stateName == TrackRecordingState.RECORDING.name
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                if (isRecording) SurveyStatusColors.FailText else SurveyStatusColors.CheckText,
                                CircleShape
                            )
                    )
                    Text(
                        text = if (isRecording) "Đang ghi tuyến GPS" else "Đã tạm dừng ghi tuyến",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Text("$sampleCount mẫu • $segmentCount đoạn", style = MonoMetricStyle)
            }
            lastSampleAccuracy?.let { acc ->
                Text(
                    text = "Độ chính xác mẫu gần nhất: ±${String.format(Locale.US, "%.1f", acc)} m",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRecording) {
                    FilledTonalButton(onClick = onPause, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tạm dừng")
                    }
                } else {
                    Button(onClick = onResume, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tiếp tục")
                    }
                }
                Button(
                    onClick = onFinish,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Kết thúc & Lưu")
                }
            }
        }
    }
}

@Composable
private fun DigitizingPanel(
    mode: DigitizingMode.Drawing,
    validation: com.example.domain.model.GeometryValidationResult?,
    onUndo: () -> Unit,
    onManualVertex: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 5.dp,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Số hóa ${mode.targetType.displayVi} (${mode.vertices.size} đỉnh)",
                    style = MaterialTheme.typography.titleSmall
                )
                TextButton(onClick = onCancel) { Text("Hủy") }
            }
            Text(
                "Chạm bản đồ để thêm đỉnh hoặc nhập tọa độ thủ công.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            validation?.let { valRes ->
                valRes.lengthMeters?.let {
                    Text("Xem trước chiều dài: ${GeodesicCalculator.formatDistance(it)}", style = MonoMetricStyle)
                }
                valRes.areaSquareMeters?.let { area ->
                    Text(
                        "Xem trước diện tích: ${GeodesicCalculator.formatArea(area)} • Chu vi: ${GeodesicCalculator.formatDistance(valRes.perimeterMeters ?: 0.0)}",
                        style = MonoMetricStyle
                    )
                }
                if (valRes.measurementMethod.isNotBlank()) {
                    Text("Phương pháp: ${valRes.measurementMethod}", style = MaterialTheme.typography.bodySmall)
                }
                if (valRes.errors.isNotEmpty()) {
                    Text(valRes.errors.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (valRes.warnings.isNotEmpty()) {
                    Text(valRes.warnings.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = SurveyStatusColors.CheckText)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onUndo,
                    enabled = mode.vertices.isNotEmpty(),
                    modifier = Modifier.testTag("undo_vertex_button")
                ) {
                    Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hoàn tác")
                }
                OutlinedButton(onClick = onManualVertex) {
                    Text("Nhập tọa độ")
                }
                Button(
                    onClick = onSave,
                    enabled = validation?.isValid == true,
                    modifier = Modifier.weight(1f).testTag("save_digitize_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lưu")
                }
            }
        }
    }
}

@Composable
private fun ManualLatLngVertexDialog(
    onDismiss: () -> Unit,
    onAdd: (Double, Double) -> Unit
) {
    var latText by remember { mutableStateOf("") }
    var lngText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm đỉnh theo tọa độ WGS84") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null },
                    label = { Text("Vĩ độ (Latitude, -90..90)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it; errorMsg = null },
                    label = { Text("Kinh độ (Longitude, -180..180)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val lat = latText.trim().toDoubleOrNull()
                val lng = lngText.trim().toDoubleOrNull()
                if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    errorMsg = "Vui lòng nhập Vĩ độ [-90, 90] và Kinh độ [-180, 180] hợp lệ."
                } else {
                    onAdd(lat, lng)
                }
            }) { Text("Thêm đỉnh") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun SaveDigitizedFeatureDialog(
    initialName: String,
    initialCode: String,
    initialLayerId: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var code by remember { mutableStateOf(initialCode) }
    var layerId by remember { mutableStateOf(initialLayerId) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lưu đối tượng khảo sát") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên đối tượng") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Mã đối tượng") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = layerId,
                    onValueChange = { layerId = it },
                    label = { Text("Lớp dữ liệu (layerId)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Ghi chú thực địa") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, code, layerId, notes) }) { Text("Lưu vào Room") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}
