package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.PlacesSearchService
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlacesCandidate
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

/**
 * Dedicated Google Maps SDK for Android screen strictly separated from MapLibre,
 * used exclusively to preview Google Places suggestions when a Maps API key is configured.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesGoogleMapDialog(
    center: GeoPoint,
    candidates: List<PlacesCandidate>,
    onDismiss: () -> Unit
) {
    val hasKey = remember { PlacesSearchService.isApiKeyConfigured() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Bản đồ gợi ý Google Places") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng bản đồ Places")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hiển thị tách biệt trên Maps SDK for Android • Dữ liệu gợi ý từ Google, Cần xác minh thực địa (không sao chép vào hồ sơ đo).",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!hasKey) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Chưa cấu hình MAPS_API_KEY",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Để hiển thị nền Maps SDK for Android và truy vấn Google Places (New), vui lòng cấu hình MAPS_API_KEY trong Secrets panel của AI Studio, bật thanh toán Google Cloud và giới hạn khóa theo Android package (vn.khaosat.bando) + SHA-1.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    val cameraState = rememberCameraPositionState {
                        position = CameraPosition.fromLatLngZoom(LatLng(center.lat, center.lng), 14.5f)
                    }
                    GoogleMap(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        cameraPositionState = cameraState
                    ) {
                        Marker(
                            state = MarkerState(position = LatLng(center.lat, center.lng)),
                            title = "Tâm cơ sở khảo sát"
                        )
                        candidates.forEach { c ->
                            Marker(
                                state = MarkerState(position = LatLng(c.pinPoint.lat, c.pinPoint.lng)),
                                title = c.name,
                                snippet = "Cần xác minh • ${c.querySource}"
                            )
                        }
                    }
                }
            }
        }
    }
}
