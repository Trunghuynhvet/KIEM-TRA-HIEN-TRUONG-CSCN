package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.domain.geo.GeodesicCalculator
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlacesCandidate
import com.example.domain.model.SourceQueryStatus
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.model.RectangularBounds
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class PlacesSearchService(private val context: Context) {

    data class SearchResponse(
        val candidates: List<PlacesCandidate>,
        val statuses: List<SourceQueryStatus>
    )

    companion object {
        val VIETNAMESE_TEXT_KEYWORDS = listOf(
            "trường học",
            "bệnh viện",
            "chợ",
            "khu xử lý chất thải sinh hoạt",
            "khu xử lý chất thải công nghiệp",
            "khu dân cư",
            "trạm cấp nước sinh hoạt",
            "trang trại chăn nuôi"
        )

        private val NEARBY_INCLUDED_TYPES = listOf(
            "school",
            "hospital",
            "market"
        )

        fun isApiKeyConfigured(key: String = BuildConfig.MAPS_API_KEY): Boolean {
            val trimmed = key.trim()
            return trimmed.isNotEmpty() &&
                !trimmed.startsWith("YOUR_", ignoreCase = true) &&
                !trimmed.startsWith("MY_", ignoreCase = true) &&
                !trimmed.contains("NOT_CONFIGURED", ignoreCase = true)
        }

        /**
         * Deduplicates Places candidates across Nearby Search and Text Search by Place ID,
         * preserving the earliest / nearest entry and combining query source labels.
         */
        fun deduplicatePlaces(candidates: List<PlacesCandidate>): List<PlacesCandidate> {
            val byId = linkedMapOf<String, PlacesCandidate>()
            for (item in candidates) {
                val existing = byId[item.placeId]
                if (existing == null) {
                    byId[item.placeId] = item
                } else {
                    val mergedSource = if (existing.querySource == item.querySource) {
                        existing.querySource
                    } else {
                        "${existing.querySource} + ${item.querySource}"
                    }
                    val bestDist = listOfNotNull(existing.distanceMeters, item.distanceMeters).minOrNull()
                    byId[item.placeId] = existing.copy(
                        querySource = mergedSource,
                        distanceMeters = bestDist,
                        address = existing.address ?: item.address
                    )
                }
            }
            return byId.values.sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
        }
    }

    private fun getOrCreateClient(): PlacesClient? {
        val key = BuildConfig.MAPS_API_KEY
        if (!isApiKeyConfigured(key)) return null
        if (!Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(context.applicationContext, key)
        }
        return Places.createClient(context.applicationContext)
    }

    suspend fun searchSurroundings(
        center: GeoPoint,
        radiusMeters: Int,
        keywords: List<String> = VIETNAMESE_TEXT_KEYWORDS
    ): SearchResponse = withContext(Dispatchers.IO) {
        val client = getOrCreateClient()
        if (client == null) {
            return@withContext SearchResponse(
                candidates = emptyList(),
                statuses = listOf(
                    SourceQueryStatus(
                        sourceName = "Google Places API (New)",
                        stateLabel = "Chưa cấu hình MAPS_API_KEY trong Secrets AI Studio (chế độ cục bộ vẫn hoạt động bình thường).",
                        isError = false,
                        isLimited = true
                    )
                )
            )
        }

        val collected = mutableListOf<PlacesCandidate>()
        val statuses = mutableListOf<SourceQueryStatus>()

        val fields = listOf(
            Place.Field.ID,
            Place.Field.DISPLAY_NAME,
            Place.Field.FORMATTED_ADDRESS,
            Place.Field.LOCATION,
            Place.Field.TYPES
        )

        // 1. Nearby Search (circular bounds)
        val nearbyRes = runCatching {
            val bounds = CircularBounds.newInstance(
                LatLng(center.lat, center.lng),
                radiusMeters.toDouble()
            )
            val req = SearchNearbyRequest.builder(bounds, fields)
                .setIncludedTypes(NEARBY_INCLUDED_TYPES)
                .setMaxResultCount(20)
                .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
                .build()
            awaitPlacesNearby(client, req)
        }
        nearbyRes.onSuccess { places ->
            val mapped = places.mapNotNull { mapPlace(it, center, "Nearby Search") }
            collected.addAll(mapped)
            val limited = places.size >= 20
            statuses.add(
                SourceQueryStatus(
                    sourceName = "Google Nearby Search",
                    stateLabel = if (limited) {
                        "Đã trả ${places.size} kết quả (đạt giới hạn trang Nearby 20 mục, có thể chưa đầy đủ toàn bộ phạm vi)."
                    } else {
                        "Đã trả ${places.size} kết quả theo vòng tròn ${radiusMeters} m."
                    },
                    isLimited = limited
                )
            )
        }.onFailure { err ->
            statuses.add(
                SourceQueryStatus(
                    sourceName = "Google Nearby Search",
                    stateLabel = formatPlacesError(err),
                    isError = true
                )
            )
        }

        // 2. Text Search (rectangular bounds enclosing circle)
        val sw = GeodesicCalculator.destinationPoint(center, 225.0, radiusMeters * 1.4142)
        val ne = GeodesicCalculator.destinationPoint(center, 45.0, radiusMeters * 1.4142)
        val rectBounds = RectangularBounds.newInstance(
            LatLng(sw.lat, sw.lng),
            LatLng(ne.lat, ne.lng)
        )

        var textSuccessCount = 0
        var textErrorMsg: String? = null
        var anyTextLimited = false
        for (kw in keywords) {
            val textRes = runCatching {
                val req = SearchByTextRequest.builder(kw, fields)
                    .setLocationBias(rectBounds)
                    .setMaxResultCount(10)
                    .build()
                awaitPlacesText(client, req)
            }
            textRes.onSuccess { places ->
                if (places.size >= 10) anyTextLimited = true
                textSuccessCount += places.size
                collected.addAll(places.mapNotNull { mapPlace(it, center, "Text Search ($kw)") })
            }.onFailure { err ->
                if (textErrorMsg == null) textErrorMsg = formatPlacesError(err)
            }
        }

        statuses.add(
            SourceQueryStatus(
                sourceName = "Google Text Search (từ khóa tiếng Việt)",
                stateLabel = when {
                    textErrorMsg != null && textSuccessCount == 0 -> textErrorMsg!!
                    anyTextLimited -> "Đã trả $textSuccessCount lượt (dùng vùng gợi ý hình chữ nhật bao vòng tra cứu; một số từ khóa đạt giới hạn 10 kết quả)."
                    else -> "Đã trả $textSuccessCount lượt theo vùng gợi ý hình chữ nhật bao vòng tra cứu ${radiusMeters} m."
                },
                isError = textErrorMsg != null && textSuccessCount == 0,
                isLimited = anyTextLimited
            )
        )

        SearchResponse(
            candidates = deduplicatePlaces(collected),
            statuses = statuses
        )
    }

    private fun mapPlace(place: Place, center: GeoPoint, source: String): PlacesCandidate? {
        val id = place.id ?: return null
        val loc = place.location ?: return null
        val pt = GeoPoint(loc.latitude, loc.longitude)
        val dist = GeodesicCalculator.geodesicDistanceMeters(center, pt)
        return PlacesCandidate(
            placeId = id,
            name = place.displayName ?: "Địa điểm Google Places",
            types = place.placeTypes ?: emptyList(),
            address = place.formattedAddress,
            pinPoint = pt,
            distanceMeters = dist,
            querySource = source
        )
    }

    private fun formatPlacesError(err: Throwable): String {
        val msg = err.message ?: err.javaClass.simpleName
        return when {
            msg.contains("OVER_QUERY_LIMIT", ignoreCase = true) ||
                msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ->
                "Hết hạn mức truy vấn Google Places (OVER_QUERY_LIMIT)."
            msg.contains("REQUEST_DENIED", ignoreCase = true) ||
                msg.contains("API_KEY", ignoreCase = true) ->
                "Khóa API Google Places không hợp lệ hoặc chưa bật thanh toán / giới hạn SHA-1 & tên gói."
            else -> "Lỗi kết nối Google Places: $msg"
        }
    }

    private suspend fun awaitPlacesNearby(
        client: PlacesClient,
        request: SearchNearbyRequest
    ): List<Place> = suspendCancellableCoroutine { cont ->
        client.searchNearby(request)
            .addOnSuccessListener { response -> cont.resume(response.places) }
            .addOnFailureListener { exc -> cont.resumeWith(Result.failure(exc)) }
    }

    private suspend fun awaitPlacesText(
        client: PlacesClient,
        request: SearchByTextRequest
    ): List<Place> = suspendCancellableCoroutine { cont ->
        client.searchByText(request)
            .addOnSuccessListener { response -> cont.resume(response.places) }
            .addOnFailureListener { exc -> cont.resumeWith(Result.failure(exc)) }
    }
}
