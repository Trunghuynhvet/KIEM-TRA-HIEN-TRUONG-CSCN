package com.example.domain.geo

import android.net.Uri
import com.example.domain.model.GeoPoint
import java.net.URLDecoder
import java.util.Locale

object GoogleMapsUrlParser {
    private val ALLOWED_HOSTS = setOf(
        "google.com",
        "www.google.com",
        "maps.google.com",
        "maps.google.com.vn",
        "google.com.vn",
        "www.google.com.vn",
        "maps.app.goo.gl",
        "goo.gl"
    )

    sealed class ParseResult {
        data class PinPoint(
            val point: GeoPoint,
            val extractedFrom: String
        ) : ParseResult()

        data class ViewportCenterOnly(
            val center: GeoPoint,
            val guidanceVi: String
        ) : ParseResult()

        data class ShortLinkUnresolved(
            val guidanceVi: String
        ) : ParseResult()

        data class Invalid(
            val reasonVi: String
        ) : ParseResult()
    }

    fun parse(rawInput: String): ParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParseResult.Invalid("Vui lòng dán liên kết Google Maps hoặc nhập tọa độ.")
        }

        // Support direct "lat, lng" coordinate paste as a convenience if it's not a URL
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val directCoord = parseLatLngPair(trimmed)
            if (directCoord != null) {
                return validateParsedPair(directCoord.first, directCoord.second, "Tọa độ trực tiếp")
            }
            return ParseResult.Invalid("Liên kết phải bắt đầu bằng https:// hoặc là cặp tọa độ Vĩ độ, Kinh độ.")
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return ParseResult.Invalid("Liên kết URL không hợp lệ.")
        val host = (uri.host ?: "").lowercase(Locale.US)
        val isAllowedHost = ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }
        if (!isAllowedHost) {
            return ParseResult.Invalid("Miền liên kết không được hỗ trợ ($host). Chỉ chấp nhận Google Maps.")
        }

        val decodedUrl = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)

        // 1. Priority 1: Explicit pin marker !3d<lat>!4d<lng> (take last match if multiple, as Google appends place pin last)
        val pin3dRegex = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
        val pin3dMatch = pin3dRegex.findAll(decodedUrl).lastOrNull()
        if (pin3dMatch != null) {
            val lat = pin3dMatch.groupValues[1].toDoubleOrNull()
            val lng = pin3dMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null) {
                return validateParsedPair(lat, lng, "Điểm ghim (!3d/!4d)")
            }
        }

        // 2. Priority 2: Explicit query parameters q=, query=, ll=, destination=, daddr=
        val paramKeys = listOf("q", "query", "ll", "destination", "daddr")
        for (key in paramKeys) {
            val value = runCatching { uri.getQueryParameter(key) }.getOrNull()
            if (!value.isNullOrBlank()) {
                val pair = parseLatLngPair(value)
                if (pair != null) {
                    return validateParsedPair(pair.first, pair.second, "Tham số điểm ghim ($key=)")
                }
            }
        }

        // Also check /place/lat,lng/ or /search/lat,lng/ path segments
        val pathCoordRegex = Regex("""/(?:place|search)/(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
        val pathMatch = pathCoordRegex.find(decodedUrl)
        if (pathMatch != null) {
            val lat = pathMatch.groupValues[1].toDoubleOrNull()
            val lng = pathMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null) {
                return validateParsedPair(lat, lng, "Điểm ghim trong đường dẫn")
            }
        }

        // 3. Check short URL without readable pin coordinates
        if (host == "maps.app.goo.gl" || host == "goo.gl") {
            return ParseResult.ShortLinkUnresolved(
                "Liên kết rút gọn ($host) chưa chứa tọa độ điểm ghim đọc được trực tiếp. " +
                    "Ứng dụng không tự gửi yêu cầu mạng tới liên kết rút gọn. " +
                    "Vui lòng mở liên kết trong Google Maps, nhấn giữ điểm cơ sở và sao chép cặp Vĩ độ, Kinh độ."
            )
        }

        // 4. Viewport center @lat,lng (DO NOT auto-select as facility pin)
        val viewportRegex = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
        val viewportMatch = viewportRegex.find(decodedUrl)
        if (viewportMatch != null) {
            val lat = viewportMatch.groupValues[1].toDoubleOrNull()
            val lng = viewportMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null) {
                val check = validateCoordinatesOrder(lat, lng)
                if (check != null) return ParseResult.Invalid(check)
                return ParseResult.ViewportCenterOnly(
                    center = GeoPoint(lat, lng),
                    guidanceVi = "Liên kết chỉ chứa tâm khung nhìn (@${lat}, ${lng}), không phải tọa độ điểm ghim cơ sở. " +
                        "Vui lòng mở Google Maps, nhấn giữ đúng vị trí cơ sở để lấy tọa độ ghim và sao chép Vĩ độ, Kinh độ."
                )
            }
        }

        return ParseResult.Invalid(
            "Không tìm thấy tọa độ điểm ghim rõ ràng trong liên kết Google Maps. " +
                "Vui lòng mở Google Maps và sao chép trực tiếp tọa độ (Vĩ độ, Kinh độ)."
        )
    }

    private fun parseLatLngPair(raw: String): Pair<Double, Double>? {
        val cleaned = raw.trim().removePrefix("loc:")
        val regex = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*[,;\s]\s*(-?\d+(?:\.\d+)?)\b""")
        val match = regex.find(cleaned) ?: return null
        val first = match.groupValues[1].toDoubleOrNull() ?: return null
        val second = match.groupValues[2].toDoubleOrNull() ?: return null
        return first to second
    }

    private fun validateParsedPair(lat: Double, lng: Double, source: String): ParseResult {
        val error = validateCoordinatesOrder(lat, lng)
        if (error != null) return ParseResult.Invalid(error)
        return ParseResult.PinPoint(GeoPoint(lat, lng), source)
    }

    private fun validateCoordinatesOrder(lat: Double, lng: Double): String? {
        if (!lat.isFinite() || !lng.isFinite()) {
            return "Tọa độ không hợp lệ."
        }
        if (kotlin.math.abs(lat) > 90.0 && kotlin.math.abs(lng) <= 90.0 && kotlin.math.abs(lat) <= 180.0) {
            return "Thứ tự tọa độ bị đảo (giá trị đầu $lat vượt quá ±90° vĩ độ). Vui lòng nhập theo thứ tự Vĩ độ, Kinh độ."
        }
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return "Tọa độ vượt ngoài giới hạn WGS84 (Vĩ độ [-90, 90], Kinh độ [-180, 180])."
        }
        return null
    }
}
