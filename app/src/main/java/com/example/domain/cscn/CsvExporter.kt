package com.example.domain.cscn

import com.example.domain.model.CscnFacilityProfile
import com.example.domain.model.CscnTargetDossier
import java.util.Locale

object CsvExporter {
    private const val UTF8_BOM = "\uFEFF"

    /**
     * Generates a UTF-8 with BOM CSV string compliant with RFC 4180 and formula-injection defense.
     * Excludes any non-exportable online suggestions (only targets with independent/permissible local sources).
     */
    fun exportCscnResults(
        facility: CscnFacilityProfile,
        targets: List<CscnTargetDossier>,
        isSampleProject: Boolean,
        authorCredit: String = "QLCN-CCCNTYTPHCM"
    ): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)

        // Metadata header rows
        if (isSampleProject) {
            sb.appendLine(row("Cảnh báo dữ liệu", "DỮ LIỆU GIẢ LẬP - CHỈ DÙNG KIỂM THỬ GIAO DIỆN"))
        }
        sb.appendLine(row("Đơn vị / Tác giả", authorCredit))
        sb.appendLine(row("Căn cứ tham chiếu", CscnComplianceEngine.CIRCULAR_REFERENCE_LABEL))
        sb.appendLine(row("Cơ sở chăn nuôi", facility.facilityName))
        sb.appendLine(row("Địa chỉ cơ sở", facility.address))
        sb.appendLine(row("Quy mô", facility.scale.labelVi))
        sb.appendLine(row("Mã chủ cơ sở", facility.ownerCode))
        sb.appendLine(row("Ngày khảo sát", facility.surveyDate))
        sb.appendLine(
            row(
                "Tọa độ tâm khảo sát (WGS84)",
                facility.center?.let {
                    String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng)
                } ?: "Chưa xác định"
            )
        )
        sb.appendLine(row("Bán kính tìm xung quanh (m)", facility.searchRadiusM.toString()))
        sb.appendLine(row("Ghi chú cách ly tự nhiên", facility.fieldIsolationNotes))
        sb.appendLine()

        // Column headers
        sb.appendLine(
            row(
                "Mã đối tượng",
                "Tên đối tượng",
                "Nhóm đối tượng",
                "Địa chỉ",
                "Ngưỡng tham chiếu (m)",
                "Khoảng cách đo (m)",
                "Đầu mút cơ sở (Vĩ độ, Kinh độ)",
                "Đầu mút đối tượng (Vĩ độ, Kinh độ)",
                "Phương pháp đo",
                "Nguồn xác minh",
                "Ngày xác minh",
                "Mã hồ sơ",
                "Tình trạng chủ sở hữu",
                "Ngoài bán kính mới",
                "Kết quả đối chiếu",
                "Diễn giải & Ghi chú hiện trường"
            )
        )

        targets.filter { it.includedInDossier }.forEach { t ->
            val m = t.measurement
            val ep1 = m?.endpoint1?.let { String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng) } ?: ""
            val ep2 = m?.endpoint2?.let { String.format(Locale.US, "%.6f, %.6f", it.lat, it.lng) } ?: ""
            val thresholdStr = t.thresholdM?.let { String.format(Locale.US, "%.0f", it) } ?: ""
            val distStr = m?.rawDistanceM?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val noteCombined = listOfNotNull(
                t.statusDetailVi.takeIf { it.isNotBlank() },
                t.fieldNotes.takeIf { it.isNotBlank() }
            ).joinToString(" | ")

            sb.appendLine(
                row(
                    t.featureId,
                    t.name,
                    t.category.labelVi,
                    t.address,
                    thresholdStr,
                    distStr,
                    ep1,
                    ep2,
                    m?.methodLabelVi ?: "",
                    t.sourceType.labelVi,
                    t.verificationDate,
                    t.recordCode,
                    t.ownershipStatus.labelVi,
                    if (t.outsideNewSearchRadius) "Có" else "Không",
                    t.complianceStatus.labelVi,
                    noteCombined
                )
            )
        }

        return sb.toString()
    }

    private fun row(vararg cells: String): String =
        cells.joinToString(",") { escapeCsvCell(it) }

    fun escapeCsvCell(raw: String): String {
        val neutralized = neutralizeFormulaInjection(raw)
        val needsQuotes = neutralized.contains(',') ||
            neutralized.contains('"') ||
            neutralized.contains('\n') ||
            neutralized.contains('\r')
        return if (needsQuotes) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    /**
     * Prevents Excel / LibreOffice Calc formula execution if a text cell starts with =, +, -, @, tab, or CR.
     */
    fun neutralizeFormulaInjection(value: String): String {
        if (value.isEmpty()) return value
        val first = value.first()
        val isDangerousPrefix = first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r' ||
            (first == '-' && value.toDoubleOrNull() == null)
        return if (isDangerousPrefix) "'$value" else value
    }
}
