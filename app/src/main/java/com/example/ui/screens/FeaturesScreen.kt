package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.geo.JtsGeometryEngine
import com.example.domain.model.GeometryType
import com.example.domain.model.SurveyFeature
import com.example.ui.components.GeometryTypeBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.viewmodel.SurveyViewModel

@Composable
fun FeaturesScreen(
    surveyViewModel: SurveyViewModel,
    onViewOnMap: (SurveyFeature) -> Unit,
    modifier: Modifier = Modifier
) {
    val features by surveyViewModel.filteredFeatures.collectAsStateWithLifecycle()
    val layers by surveyViewModel.layers.collectAsStateWithLifecycle()
    val searchQuery by surveyViewModel.searchQuery.collectAsStateWithLifecycle()
    val filterLayerId by surveyViewModel.filterLayerId.collectAsStateWithLifecycle()

    var typeFilter by remember { mutableStateOf<GeometryType?>(null) }

    val displayed = remember(features, typeFilter) {
        if (typeFilter == null) features else features.filter {
            when (typeFilter) {
                GeometryType.POINT -> it.geometry.type == GeometryType.POINT || it.geometry.type == GeometryType.MULTI_POINT
                GeometryType.LINE_STRING -> it.geometry.type == GeometryType.LINE_STRING || it.geometry.type == GeometryType.MULTI_LINE_STRING
                GeometryType.POLYGON -> it.geometry.type == GeometryType.POLYGON || it.geometry.type == GeometryType.MULTI_POLYGON
                else -> true
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Đối tượng khảo sát (${displayed.size})",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { surveyViewModel.setSearchQuery(it) },
            placeholder = { Text("Tìm tên, mã đối tượng...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { surveyViewModel.setSearchQuery("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Xóa tìm kiếm")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feature_search_input")
        )

        // Filter by geometry type + layers
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = typeFilter == null,
                onClick = { typeFilter = null },
                label = { Text("Tất cả hình") }
            )
            FilterChip(
                selected = typeFilter == GeometryType.POINT,
                onClick = { typeFilter = if (typeFilter == GeometryType.POINT) null else GeometryType.POINT },
                label = { Text("Điểm") }
            )
            FilterChip(
                selected = typeFilter == GeometryType.LINE_STRING,
                onClick = { typeFilter = if (typeFilter == GeometryType.LINE_STRING) null else GeometryType.LINE_STRING },
                label = { Text("Đường") }
            )
            FilterChip(
                selected = typeFilter == GeometryType.POLYGON,
                onClick = { typeFilter = if (typeFilter == GeometryType.POLYGON) null else GeometryType.POLYGON },
                label = { Text("Vùng") }
            )
        }

        if (layers.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterLayerId == null,
                    onClick = { surveyViewModel.setFilterLayer(null) },
                    label = { Text("Mọi lớp") }
                )
                layers.forEach { l ->
                    FilterChip(
                        selected = filterLayerId == l.layerId,
                        onClick = { surveyViewModel.setFilterLayer(if (filterLayerId == l.layerId) null else l.layerId) },
                        label = { Text(l.name) }
                    )
                }
            }
        }

        if (displayed.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Chưa có đối tượng phù hợp", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Vẽ trực tiếp trên bản đồ, ghi tuyến GPS hoặc mở dữ liệu GeoJSON trong mục Dự án.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(displayed, key = { it.id }) { feat ->
                    FeatureItemCard(
                        feature = feat,
                        onViewOnMap = { onViewOnMap(feat) },
                        onDelete = { surveyViewModel.deleteFeature(feat) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureItemCard(
    feature: SurveyFeature,
    onViewOnMap: () -> Unit,
    onDelete: () -> Unit
) {
    val validation = remember(feature) { JtsGeometryEngine.validateAndMeasure(feature.geometry) }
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
                    Text(feature.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Mã: ${feature.featureCode} • Lớp: ${feature.layerId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Xóa đối tượng", tint = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GeometryTypeBadge(feature.geometry.type)
                StatusPill(
                    text = feature.statusLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (feature.role != com.example.domain.model.FeatureRole.NONE) {
                    StatusPill(
                        text = feature.role.labelVi,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            validation.lengthMeters?.let {
                Text("Chiều dài: ${GeodesicCalculator.formatDistance(it)}", style = MonoMetricStyle)
            }
            validation.areaSquareMeters?.let { area ->
                Text(
                    "Diện tích: ${GeodesicCalculator.formatArea(area)} • Chu vi: ${GeodesicCalculator.formatDistance(validation.perimeterMeters ?: 0.0)}",
                    style = MonoMetricStyle
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(
                    onClick = onViewOnMap,
                    modifier = Modifier.testTag("view_on_map_${feature.id}")
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Xem trên bản đồ")
                }
            }
        }
    }
}
