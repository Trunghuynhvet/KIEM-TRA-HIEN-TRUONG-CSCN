package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.CscnCategory
import com.example.domain.model.CscnTargetDossier
import com.example.domain.model.GeometrySourceType
import com.example.domain.model.GeometryType
import com.example.domain.model.PlacesCandidate
import com.example.ui.screens.CscnWorkflowScreen
import com.example.ui.screens.FeaturesScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.theme.BanDoKhaoSatTheme
import com.example.ui.viewmodel.CscnViewModel
import com.example.ui.viewmodel.DigitizingMode
import com.example.ui.viewmodel.SurveyViewModel
import kotlinx.coroutines.flow.merge

enum class MainTab(val route: String, val labelVi: String) {
    MAP("map", "Bản đồ"),
    FEATURES("features", "Đối tượng"),
    PROJECTS("projects", "Dự án")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BanDoKhaoSatTheme {
                BanDoKhaoSatAppRoot()
            }
        }
    }
}

@Composable
fun BanDoKhaoSatAppRoot(
    surveyViewModel: SurveyViewModel = viewModel(),
    cscnViewModel: CscnViewModel = viewModel()
) {
    val activeProjectId by surveyViewModel.activeProjectId.collectAsStateWithLifecycle()
    val digitizingMode by surveyViewModel.digitizingMode.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(MainTab.MAP) }
    var showCscnWorkflow by rememberSaveable { mutableStateOf(false) }

    // Pending digitizing callbacks when CSCN workflow launches map drawing
    var pendingSourceDraw by remember {
        mutableStateOf<Triple<GeometrySourceType, String, Pair<String, String>>?>(null)
    }
    var pendingTargetShapeDraw by remember {
        mutableStateOf<Pair<CscnTargetDossier, Triple<GeometrySourceType, String, Pair<String, String>>>?>(null)
    }
    var pendingNewTargetDraw by remember {
        mutableStateOf<Triple<PlacesCandidate, CscnCategory, Triple<GeometrySourceType, String, String>>?>(null)
    }

    LaunchedEffect(activeProjectId) {
        activeProjectId?.let { cscnViewModel.bindProject(it) }
    }

    LaunchedEffect(Unit) {
        merge(surveyViewModel.uiMessage, cscnViewModel.cscnMessage).collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Intercept digitizing completion if initiated by CSCN workflow
    val drawing = digitizingMode as? DigitizingMode.Drawing
    val hasPendingCscnDraw = pendingSourceDraw != null || pendingTargetShapeDraw != null || pendingNewTargetDraw != null

    // Override save behavior cleanly when drawing for CSCN:
    // SurveyViewModel handles standard digitizing; for CSCN we also provide a direct hook below.
    LaunchedEffect(digitizingMode) {
        // When user cancels digitizing manually, clear pending CSCN draw requests
        if (digitizingMode is DigitizingMode.None && hasPendingCscnDraw) {
            pendingSourceDraw = null
            pendingTargetShapeDraw = null
            pendingNewTargetDraw = null
        }
    }

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 600

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!showCscnWorkflow && !isExpandedWidth) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            MainTab.MAP -> Icons.Default.Map
                            MainTab.FEATURES -> Icons.Default.FormatListBulleted
                            MainTab.PROJECTS -> Icons.Default.Folder
                        }
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(icon, contentDescription = tab.labelVi) },
                            label = { Text(tab.labelVi) },
                            modifier = Modifier.testTag("nav_tab_${tab.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!showCscnWorkflow && isExpandedWidth) {
                NavigationRail {
                    MainTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            MainTab.MAP -> Icons.Default.Map
                            MainTab.FEATURES -> Icons.Default.FormatListBulleted
                            MainTab.PROJECTS -> Icons.Default.Folder
                        }
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(icon, contentDescription = tab.labelVi) },
                            label = { Text(tab.labelVi) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                if (showCscnWorkflow) {
                    CscnWorkflowScreen(
                        surveyViewModel = surveyViewModel,
                        cscnViewModel = cscnViewModel,
                        onClose = { showCscnWorkflow = false },
                        onRequestMapPickForCenter = {
                            showCscnWorkflow = false
                            currentTab = MainTab.MAP
                            surveyViewModel.requestMapPointPick("Chọn tâm cơ sở CSCN") { pt ->
                                cscnViewModel.confirmFacilityCenter(pt.lat, pt.lng)
                                showCscnWorkflow = true
                            }
                        },
                        onRequestDrawSourceShape = { gType, srcType, label, date, recCode ->
                            pendingSourceDraw = Triple(srcType, label, date to recCode)
                            showCscnWorkflow = false
                            currentTab = MainTab.MAP
                            surveyViewModel.startDigitizing(
                                type = gType,
                                cscnSourceShapeMode = true
                            )
                        },
                        onRequestDrawTargetShape = { dossier, gType, srcType, label, date, recCode ->
                            pendingTargetShapeDraw = dossier to Triple(srcType, label, date to recCode)
                            showCscnWorkflow = false
                            currentTab = MainTab.MAP
                            surveyViewModel.startDigitizing(
                                type = gType,
                                cscnTargetId = dossier.featureId
                            )
                        },
                        onRequestDrawNewTargetFromPlace = { place, cat, gType, srcType, date, recCode ->
                            pendingNewTargetDraw = Triple(place, cat, Triple(srcType, date, recCode))
                            showCscnWorkflow = false
                            currentTab = MainTab.MAP
                            surveyViewModel.startDigitizing(type = gType)
                            surveyViewModel.flyToPoint(place.pinPoint, 17.5)
                        },
                        onFocusMeasurementOnMap = { dossier ->
                            showCscnWorkflow = false
                            currentTab = MainTab.MAP
                            val pts = buildList {
                                dossier.measurement?.let {
                                    add(it.endpoint1)
                                    add(it.endpoint2)
                                }
                                addAll(dossier.shapes.flatMap { it.geometry.allPoints() })
                            }
                            surveyViewModel.fitPoints(pts)
                        }
                    )
                } else {
                    when (currentTab) {
                        MainTab.MAP -> {
                            MapScreenWithCscnHook(
                                surveyViewModel = surveyViewModel,
                                cscnViewModel = cscnViewModel,
                                pendingSourceDraw = pendingSourceDraw,
                                pendingTargetShapeDraw = pendingTargetShapeDraw,
                                pendingNewTargetDraw = pendingNewTargetDraw,
                                onConsumeCscnDraw = {
                                    pendingSourceDraw = null
                                    pendingTargetShapeDraw = null
                                    pendingNewTargetDraw = null
                                    showCscnWorkflow = true
                                },
                                onOpenCscnWorkflow = { showCscnWorkflow = true }
                            )
                        }
                        MainTab.FEATURES -> {
                            FeaturesScreen(
                                surveyViewModel = surveyViewModel,
                                onViewOnMap = { feature ->
                                    currentTab = MainTab.MAP
                                    surveyViewModel.selectFeature(feature)
                                }
                            )
                        }
                        MainTab.PROJECTS -> {
                            ProjectsScreen(
                                surveyViewModel = surveyViewModel,
                                onOpenCscnWorkflow = { showCscnWorkflow = true }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapScreenWithCscnHook(
    surveyViewModel: SurveyViewModel,
    cscnViewModel: CscnViewModel,
    pendingSourceDraw: Triple<GeometrySourceType, String, Pair<String, String>>?,
    pendingTargetShapeDraw: Pair<CscnTargetDossier, Triple<GeometrySourceType, String, Pair<String, String>>>?,
    pendingNewTargetDraw: Triple<PlacesCandidate, CscnCategory, Triple<GeometrySourceType, String, String>>?,
    onConsumeCscnDraw: () -> Unit,
    onOpenCscnWorkflow: () -> Unit
) {
    val digitizingMode by surveyViewModel.digitizingMode.collectAsStateWithLifecycle()
    val drawing = digitizingMode as? DigitizingMode.Drawing

    Box(modifier = Modifier.fillMaxSize()) {
        MapScreen(
            surveyViewModel = surveyViewModel,
            cscnViewModel = cscnViewModel,
            onOpenCscnWorkflow = onOpenCscnWorkflow
        )

        // If drawing was launched by CSCN workflow, provide a clear direct completion bar
        if (drawing != null && (pendingSourceDraw != null || pendingTargetShapeDraw != null || pendingNewTargetDraw != null)) {
            val geom = surveyViewModel.buildGeometryFromDraft(drawing)
            val valid = geom != null && com.example.domain.geo.JtsGeometryEngine.validateAndMeasure(geom).isValid
            androidx.compose.material3.Surface(
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopCenter)
                    .padding(top = 84.dp, start = 16.dp, end = 16.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer,
                shape = androidx.compose.material3.MaterialTheme.shapes.medium,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đang vẽ cho hồ sơ CSCN (${drawing.vertices.size} đỉnh)",
                        style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.Button(
                        enabled = valid,
                        onClick = {
                            if (geom != null) {
                                pendingSourceDraw?.let { (srcType, label, meta) ->
                                    cscnViewModel.addSourceShape(label, geom, srcType, meta.first, meta.second)
                                }
                                pendingTargetShapeDraw?.let { (dossier, info) ->
                                    cscnViewModel.addShapeToTarget(dossier, info.second, geom, info.first, info.third.first, info.third.second)
                                }
                                pendingNewTargetDraw?.let { (place, cat, info) ->
                                    cscnViewModel.createNewLocalTargetFromField(
                                        name = place.name,
                                        address = place.address ?: "",
                                        category = cat,
                                        geometry = geom,
                                        sourceType = info.first,
                                        verificationDate = info.second,
                                        recordCode = info.third,
                                        linkedPlaceId = place.placeId
                                    )
                                }
                                surveyViewModel.cancelDigitizing()
                                onConsumeCscnDraw()
                            }
                        }
                    ) {
                        Text("Hoàn tất về CSCN")
                    }
                }
            }
        }
    }
}
