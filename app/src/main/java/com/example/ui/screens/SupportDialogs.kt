package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.geo.Vn2000Transform
import com.example.domain.model.BursaWolfParams
import com.example.domain.model.ControlPointCheck
import com.example.domain.model.GeoPoint
import com.example.domain.model.Vn2000Configuration
import com.example.domain.model.Vn2000ConversionResult
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.SurveyStatusColors
import com.example.ui.viewmodel.GeoJsonImportPreview
import com.example.ui.viewmodel.SampleLoadPrompt
import java.util.Locale

@Composable
fun GeoJsonPreviewDialog(
    preview: GeoJsonImportPreview,
    onDismiss: () -> Unit,
    onConfirmIntoCurrent: () -> Unit,
    onConfirmAsNewSample: () -> Unit
) {
    val p = preview.parsed
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xem trước nhập GeoJSON") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tệp: ${preview.fileName}", style = MaterialTheme.typography.labelLarge)
                Text("Số đối tượng hợp lệ: ${p.features.size}", style = MaterialTheme.typography.bodyMedium)
                if (p.geometryCounts.isNotEmpty()) {
                    Text(
                        "Kiểu hình học: " + p.geometryCounts.entries.joinToString { "${it.key.displayVi}: ${it.value}" },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (p.demoMetadata != null) {
                    Surface(
                        color = SurveyStatusColors.CheckContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            "Phát hiện demoMetadata (bộ dữ liệu mẫu CSCN). Nên mở thành dự án mẫu riêng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SurveyStatusColors.CheckText,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (p.errors.isNotEmpty()) {
                    Text("Lỗi phát hiện (${p.errors.size}):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    p.errors.take(6).forEach { err ->
                        Text("• $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (p.warnings.isNotEmpty()) {
                    Text("Cảnh báo (${p.warnings.size}):", style = MaterialTheme.typography.labelMedium, color = SurveyStatusColors.CheckText)
                    p.warnings.take(4).forEach { w ->
                        Text("• $w", style = MaterialTheme.typography.bodySmall, color = SurveyStatusColors.CheckText)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.demoMetadata != null) {
                    Button(
                        onClick = onConfirmAsNewSample,
                        enabled = p.features.isNotEmpty()
                    ) { Text("Mở dự án mẫu") }
                } else {
                    Button(
                        onClick = onConfirmIntoCurrent,
                        enabled = p.features.isNotEmpty()
                    ) { Text("Nhập vào dự án") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
fun SampleDataPromptDialog(
    prompt: SampleLoadPrompt,
    onDismiss: () -> Unit,
    onPickGeoJsonFile: () -> Unit,
    onOpenExisting: (String) -> Unit,
    onCreateCopy: (String) -> Unit
) {
    when (prompt) {
        is SampleLoadPrompt.MissingSampleAsset -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Chưa có dữ liệu mẫu") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Chưa có dữ liệu mẫu đóng gói sẵn trong ứng dụng.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Nếu mở mã nguồn bằng Android Studio, vui lòng chép tệp dữ liệu mẫu vào đúng vị trí:",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                "app/src/main/assets/du_lieu_mau_gis_tphcm.geojson",
                                style = MonoCoordinateStyle,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Text(
                            "Hoặc chọn trực tiếp tệp GeoJSON mẫu từ bộ nhớ thiết bị ngay bên dưới:",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onPickGeoJsonFile,
                        modifier = Modifier.testTag("pick_sample_geojson_button")
                    ) {
                        Text("Chọn tệp GeoJSON")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Đóng") }
                }
            )
        }
        is SampleLoadPrompt.DuplicateSampleExists -> {
            val latest = prompt.existingProjects.first()
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Dự án dữ liệu mẫu đã tồn tại") },
                text = {
                    Text("Đã có dự án \"${latest.name}\" trên thiết bị. Bạn muốn mở lại dự án đã tạo hay tạo bản sao mới để tránh nạp trùng?")
                },
                confirmButton = {
                    Button(onClick = { onOpenExisting(latest.id) }) {
                        Text("Mở dự án đã tạo")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onCreateCopy(prompt.rawJson) }) {
                            Text("Tạo bản sao")
                        }
                        TextButton(onClick = onDismiss) { Text("Đóng") }
                    }
                }
            )
        }
    }
}

@Composable
fun Vn2000ConfigDialog(
    currentConfig: Vn2000Configuration,
    onDismiss: () -> Unit,
    onVerifyAndSave: (Vn2000Configuration, ControlPointCheck?) -> Unit
) {
    var crsName by remember { mutableStateOf(currentConfig.crsNameOrEpsg) }
    var zoneDeg by remember { mutableStateOf(currentConfig.zoneTypeDeg) }
    var centralMeridian by remember { mutableStateOf(currentConfig.centralMeridianDeg.toString()) }
    var dx by remember { mutableStateOf(currentConfig.datumParams.dxMeters.toString()) }
    var dy by remember { mutableStateOf(currentConfig.datumParams.dyMeters.toString()) }
    var dz by remember { mutableStateOf(currentConfig.datumParams.dzMeters.toString()) }
    var rx by remember { mutableStateOf(currentConfig.datumParams.rxArcSec.toString()) }
    var ry by remember { mutableStateOf(currentConfig.datumParams.ryArcSec.toString()) }
    var rz by remember { mutableStateOf(currentConfig.datumParams.rzArcSec.toString()) }
    var scalePpm by remember { mutableStateOf(currentConfig.datumParams.scalePpm.toString()) }

    var cpLat by remember { mutableStateOf(currentConfig.controlPoint?.wgs84Lat?.toString() ?: "") }
    var cpLng by remember { mutableStateOf(currentConfig.controlPoint?.wgs84Lng?.toString() ?: "") }
    var cpExpectedE by remember { mutableStateOf(currentConfig.controlPoint?.expectedEastingM?.toString() ?: "") }
    var cpExpectedN by remember { mutableStateOf(currentConfig.controlPoint?.expectedNorthingM?.toString() ?: "") }

    val draftConfig = Vn2000Configuration(
        crsNameOrEpsg = crsName.trim(),
        zoneTypeDeg = zoneDeg,
        centralMeridianDeg = centralMeridian.toDoubleOrNull() ?: 105.75,
        scaleFactor = if (zoneDeg == 3) 0.9999 else 0.9996,
        datumParams = BursaWolfParams(
            dxMeters = dx.toDoubleOrNull() ?: 0.0,
            dyMeters = dy.toDoubleOrNull() ?: 0.0,
            dzMeters = dz.toDoubleOrNull() ?: 0.0,
            rxArcSec = rx.toDoubleOrNull() ?: 0.0,
            ryArcSec = ry.toDoubleOrNull() ?: 0.0,
            rzArcSec = rz.toDoubleOrNull() ?: 0.0,
            scalePpm = scalePpm.toDoubleOrNull() ?: 0.0
        ),
        controlPoint = currentConfig.controlPoint
    )

    val previewCheck = remember(draftConfig, cpLat, cpLng, cpExpectedE, cpExpectedN) {
        val lat = cpLat.toDoubleOrNull()
        val lng = cpLng.toDoubleOrNull()
        val expE = cpExpectedE.toDoubleOrNull()
        val expN = cpExpectedN.toDoubleOrNull()
        if (lat != null && lng != null && expE != null && expN != null && draftConfig.datumParams.isConfigured()) {
            Vn2000Transform.evaluateControlPoint(
                draftConfig,
                ControlPointCheck(
                    label = "Điểm đối chứng độc lập",
                    wgs84Lat = lat,
                    wgs84Lng = lng,
                    expectedEastingM = expE,
                    expectedNorthingM = expN
                )
            )
        } else {
            null
        }
    }

    val previewResult = remember(draftConfig, previewCheck) {
        val checkedConfig = draftConfig.copy(controlPoint = previewCheck)
        val testPt = previewCheck?.let { GeoPoint(it.wgs84Lat, it.wgs84Lng) } ?: GeoPoint(10.7769, 106.7009)
        Vn2000Transform.convertWgs84ToVn2000(testPt, checkedConfig)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cấu hình hệ tọa độ VN-2000") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = when (previewResult) {
                        is Vn2000ConversionResult.Verified -> SurveyStatusColors.PassContainer
                        is Vn2000ConversionResult.Unverified -> SurveyStatusColors.CheckContainer
                    },
                    shape = MaterialTheme.shapes.small
                ) {
                    val msg = when (previewResult) {
                        is Vn2000ConversionResult.Verified ->
                            "Đã kiểm chứng (${previewResult.crsLabel}) • E: ${String.format(Locale.US, "%.3f", previewResult.eastingM)} m, N: ${String.format(Locale.US, "%.3f", previewResult.northingM)} m (sai số ${String.format(Locale.US, "%.3f", previewResult.controlErrorM)} m)"
                        is Vn2000ConversionResult.Unverified -> previewResult.message
                    }
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                OutlinedTextField(
                    value = crsName,
                    onValueChange = { crsName = it },
                    label = { Text("Định nghĩa CRS / EPSG (vd: EPSG:9210)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = zoneDeg == 3, onClick = { zoneDeg = 3 }, label = { Text("Múi 3° (k₀=0.9999)") })
                    FilterChip(selected = zoneDeg == 6, onClick = { zoneDeg = 6 }, label = { Text("Múi 6° (k₀=0.9996)") })
                }

                OutlinedTextField(
                    value = centralMeridian,
                    onValueChange = { centralMeridian = it },
                    label = { Text("Kinh tuyến trục (°)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Tham số chuyển datum 7 thông số (Bursa-Wolf)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = dx, onValueChange = { dx = it }, label = { Text("dX (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = dy, onValueChange = { dy = it }, label = { Text("dY (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = dz, onValueChange = { dz = it }, label = { Text("dZ (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = rx, onValueChange = { rx = it }, label = { Text("rX (\")") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = ry, onValueChange = { ry = it }, label = { Text("rY (\")") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = rz, onValueChange = { rz = it }, label = { Text("rZ (\")") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(
                    value = scalePpm,
                    onValueChange = { scalePpm = it },
                    label = { Text("Hệ số tỷ lệ (ppm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Điểm đối chứng độc lập (bắt buộc để mở chuyển đổi)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = cpLat, onValueChange = { cpLat = it }, label = { Text("Vĩ độ WGS84") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = cpLng, onValueChange = { cpLng = it }, label = { Text("Kinh độ WGS84") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = cpExpectedE, onValueChange = { cpExpectedE = it }, label = { Text("Easting chuẩn (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = cpExpectedN, onValueChange = { cpExpectedN = it }, label = { Text("Northing chuẩn (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                previewCheck?.let { chk ->
                    Text(
                        text = if (chk.passed) {
                            "Kiểm tra điểm đối chứng: ĐẠT (sai số ${String.format(Locale.US, "%.3f", chk.measuredErrorM ?: 0.0)} m ≤ ${chk.maxToleranceM} m)"
                        } else {
                            "Kiểm tra điểm đối chứng: KHÔNG ĐẠT (sai số ${String.format(Locale.US, "%.3f", chk.measuredErrorM ?: 0.0)} m > ${chk.maxToleranceM} m)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (chk.passed) SurveyStatusColors.PassText else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onVerifyAndSave(draftConfig, previewCheck)
                onDismiss()
            }) { Text("Kiểm chứng & Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
