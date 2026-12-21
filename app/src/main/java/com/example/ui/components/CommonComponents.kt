package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.model.ComplianceStatus
import com.example.domain.model.GeoPoint
import com.example.domain.model.GeometryType
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.SurveyStatusColors

@Composable
fun ComplianceStatusBadge(
    status: ComplianceStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (status) {
        ComplianceStatus.MEETS_THRESHOLD -> Triple(
            SurveyStatusColors.PassContainer,
            SurveyStatusColors.PassText,
            Icons.Default.CheckCircle
        )
        ComplianceStatus.BELOW_THRESHOLD -> Triple(
            SurveyStatusColors.FailContainer,
            SurveyStatusColors.FailText,
            Icons.Default.Error
        )
        ComplianceStatus.NEEDS_CHECK -> Triple(
            SurveyStatusColors.CheckContainer,
            SurveyStatusColors.CheckText,
            Icons.Default.Warning
        )
        ComplianceStatus.NOT_APPLICABLE -> Triple(
            SurveyStatusColors.NaContainer,
            SurveyStatusColors.NaText,
            Icons.Default.Info
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = status.labelVi,
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = status.labelVi,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun GeometryTypeBadge(
    type: GeometryType,
    modifier: Modifier = Modifier
) {
    val (color, icon) = when (type) {
        GeometryType.POINT, GeometryType.MULTI_POINT ->
            SurveyStatusColors.PointFill to Icons.Default.LocationOn
        GeometryType.LINE_STRING, GeometryType.MULTI_LINE_STRING ->
            SurveyStatusColors.LineStroke to Icons.Default.Timeline
        GeometryType.POLYGON, GeometryType.MULTI_POLYGON ->
            SurveyStatusColors.PolygonFill to Icons.Default.Hexagon
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = type.displayVi,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = type.displayVi,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun CoordinateReadoutCard(
    point: GeoPoint,
    title: String = "Tọa độ WGS84",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vĩ độ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(GeodesicCalculator.formatDecimalCoord(point.lat), style = MonoCoordinateStyle)
                    Text(GeodesicCalculator.formatDms(point.lat, isLat = true), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Kinh độ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(GeodesicCalculator.formatDecimalCoord(point.lng), style = MonoCoordinateStyle)
                    Text(GeodesicCalculator.formatDms(point.lng, isLat = false), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.Medium
        )
    }
}
