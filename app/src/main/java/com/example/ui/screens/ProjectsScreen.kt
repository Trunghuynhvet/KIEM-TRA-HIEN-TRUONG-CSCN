package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferences
import com.example.domain.cscn.CscnComplianceEngine
import com.example.ui.components.StatusPill
import com.example.ui.theme.SurveyStatusColors
import com.example.ui.viewmodel.SurveyViewModel

@Composable
fun ProjectsScreen(
    surveyViewModel: SurveyViewModel,
    onOpenCscnWorkflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val projects by surveyViewModel.projects.collectAsStateWithLifecycle()
    val activeProject by surveyViewModel.activeProject.collectAsStateWithLifecycle()
    val features by surveyViewModel.features.collectAsStateWithLifecycle()
    val useOnlineBasemap by surveyViewModel.useOnlineBasemap.collectAsStateWithLifecycle()
    val onlineStyleUrl by surveyViewModel.onlineStyleUrl.collectAsStateWithLifecycle()
    val vn2000Config by surveyViewModel.vn2000Config.collectAsStateWithLifecycle()
    val importPreview by surveyViewModel.importPreview.collectAsStateWithLifecycle()
    val samplePrompt by surveyViewModel.samplePrompt.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showVn2000Dialog by remember { mutableStateOf(false) }
    var styleUrlDraft by remember(onlineStyleUrl) { mutableStateOf(onlineStyleUrl) }

    val openGeoJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            surveyViewModel.previewGeoJsonFromUri(uri, uri.lastPathSegment ?: "du_lieu.geojson")
        }
    }

    val exportGeoJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/geo+json")
    ) { uri: Uri? ->
        if (uri != null) {
            surveyViewModel.exportActiveProjectGeoJsonToUri(uri)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dự án & Dữ liệu", style = MaterialTheme.typography.headlineSmall)
                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_project_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tạo mới")
                }
            }
        }

        // Active Project Detail Card
        item {
            activeProject?.let { proj ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dự án đang mở", style = MaterialTheme.typography.labelMedium)
                                Text(proj.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${features.size} đối tượng • ${if (proj.isSample) "Dữ liệu mẫu (giả lập)" else "Khảo sát thực địa"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(Icons.Default.CheckCircle, contentDescription = "Đang hoạt động", tint = MaterialTheme.colorScheme.primary)
                        }

                        Button(
                            onClick = onOpenCscnWorkflow,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_cscn_from_project_button")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Xác định xung quanh (CSCN)")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    openGeoJsonLauncher.launch(arrayOf("application/geo+json", "application/json", "*/*"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_geojson_button")
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Nhập GeoJSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    val safeName = proj.name.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".geojson"
                                    exportGeoJsonLauncher.launch(safeName)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_geojson_button")
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Xuất GeoJSON")
                            }
                        }
                    }
                }
            }
        }

        // Open Sample Data Button
        item {
            FilledTonalButton(
                onClick = { surveyViewModel.openSampleDataFlow() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_sample_data_button")
            ) {
                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Mở dữ liệu mẫu")
            }
        }

        // Project list header
        item {
            Text("Danh sách dự án đã lưu (${projects.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(projects, key = { it.id }) { proj ->
            val isCurrent = proj.id == activeProject?.id
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(proj.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (proj.description.isNotBlank()) {
                            Text(proj.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (proj.isSample) {
                            StatusPill("Dữ liệu mẫu", SurveyStatusColors.CheckContainer, SurveyStatusColors.CheckText)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isCurrent) {
                            TextButton(onClick = { surveyViewModel.selectProject(proj.id) }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mở")
                            }
                        }
                        if (projects.size > 1) {
                            IconButton(onClick = { surveyViewModel.deleteProject(proj.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa dự án", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // CRS & Basemap settings
        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("Hệ quy chiếu & Bản đồ nền", style = MaterialTheme.typography.titleMedium)
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hệ tọa độ VN-2000", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (vn2000Config.isVerifiedAndReady()) {
                                    "Đã kiểm chứng: ${vn2000Config.crsNameOrEpsg} (KT trục ${vn2000Config.centralMeridianDeg}°)"
                                } else {
                                    "Chưa có cấu hình VN-2000 đã kiểm chứng"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (vn2000Config.isVerifiedAndReady()) SurveyStatusColors.PassText else SurveyStatusColors.CheckText
                            )
                        }
                        OutlinedButton(
                            onClick = { showVn2000Dialog = true },
                            modifier = Modifier.testTag("open_vn2000_config_button")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cấu hình")
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dùng bản đồ nền trực tuyến", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (useOnlineBasemap) {
                                    "Đang bật (${AppPreferences.DEFAULT_ONLINE_ATTRIBUTION})"
                                } else {
                                    "Đang tắt — Chỉ hiển thị lớp dữ liệu đã lưu"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useOnlineBasemap,
                            onCheckedChange = { enabled ->
                                surveyViewModel.setBasemapMode(enabled, styleUrlDraft)
                            }
                        )
                    }

                    OutlinedTextField(
                        value = styleUrlDraft,
                        onValueChange = { styleUrlDraft = it },
                        label = { Text("URL Style MapLibre (https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { surveyViewModel.setBasemapMode(true, styleUrlDraft) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Áp dụng nền")
                        }
                        TextButton(onClick = {
                            styleUrlDraft = AppPreferences.DEFAULT_ONLINE_STYLE_URL
                            surveyViewModel.setBasemapMode(false)
                        }) {
                            Text("Về nền trơn")
                        }
                    }
                }
            }
        }

        // Author & Reference info
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Bản đồ Khảo sát · Định vị dữ liệu xung quanh CSCN", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("Tác giả: QLCN-CCCNTYTPHCM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Tài liệu tham chiếu quy tắc: ${CscnComplianceEngine.CIRCULAR_REFERENCE_LABEL}. " +
                            "Dữ liệu khảo sát lưu cục bộ trên thiết bị bằng Room (WGS84), không yêu cầu tài khoản hay khóa Gemini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc ->
                showCreateDialog = false
                surveyViewModel.createNewProject(name, desc)
            }
        )
    }

    if (showVn2000Dialog) {
        Vn2000ConfigDialog(
            currentConfig = vn2000Config,
            onDismiss = { showVn2000Dialog = false },
            onVerifyAndSave = { cfg, cp ->
                surveyViewModel.saveAndVerifyVn2000Config(cfg, cp)
            }
        )
    }

    importPreview?.let { preview ->
        GeoJsonPreviewDialog(
            preview = preview,
            onDismiss = { surveyViewModel.dismissImportPreview() },
            onConfirmIntoCurrent = { surveyViewModel.confirmImportPreview(asNewSampleProject = false) },
            onConfirmAsNewSample = { surveyViewModel.confirmImportPreview(asNewSampleProject = true) }
        )
    }

    samplePrompt?.let { prompt ->
        SampleDataPromptDialog(
            prompt = prompt,
            onDismiss = { surveyViewModel.dismissSamplePrompt() },
            onPickGeoJsonFile = {
                surveyViewModel.dismissSamplePrompt()
                openGeoJsonLauncher.launch(arrayOf("application/geo+json", "application/json", "*/*"))
            },
            onOpenExisting = { projId ->
                surveyViewModel.dismissSamplePrompt()
                surveyViewModel.selectProject(projId)
            },
            onCreateCopy = { rawJson ->
                surveyViewModel.createSampleProjectNow(rawJson, " (Bản sao)")
            }
        )
    }
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo dự án khảo sát mới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên dự án") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Mô tả / Khu vực") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, desc) }) { Text("Tạo dự án") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
