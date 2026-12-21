package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.BursaWolfParams
import com.example.domain.model.ControlPointCheck
import com.example.domain.model.Vn2000Configuration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.surveyDataStore: DataStore<Preferences> by preferencesDataStore(name = "survey_prefs")

class AppPreferences(private val context: Context) {

    companion object {
        const val DEFAULT_ONLINE_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
        const val DEFAULT_ONLINE_ATTRIBUTION = "© OpenStreetMap contributors • OpenFreeMap"

        private val KEY_ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        private val KEY_USE_ONLINE_BASEMAP = booleanPreferencesKey("use_online_basemap")
        private val KEY_ONLINE_STYLE_URL = stringPreferencesKey("online_style_url")
        private val KEY_VN2000_JSON = stringPreferencesKey("vn2000_config_json")
    }

    val activeProjectId: Flow<String?> = context.surveyDataStore.data.map { it[KEY_ACTIVE_PROJECT_ID] }

    val useOnlineBasemap: Flow<Boolean> = context.surveyDataStore.data.map { it[KEY_USE_ONLINE_BASEMAP] ?: false }

    val onlineStyleUrl: Flow<String> = context.surveyDataStore.data.map {
        it[KEY_ONLINE_STYLE_URL]?.takeIf { url -> url.isNotBlank() } ?: DEFAULT_ONLINE_STYLE_URL
    }

    val vn2000Config: Flow<Vn2000Configuration> = context.surveyDataStore.data.map { prefs ->
        val raw = prefs[KEY_VN2000_JSON]
        if (raw.isNullOrBlank()) Vn2000Configuration() else decodeVn2000(raw)
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.surveyDataStore.edit { it[KEY_ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setBasemapMode(useOnline: Boolean, styleUrl: String? = null) {
        context.surveyDataStore.edit { prefs ->
            prefs[KEY_USE_ONLINE_BASEMAP] = useOnline
            if (!styleUrl.isNullOrBlank()) {
                prefs[KEY_ONLINE_STYLE_URL] = styleUrl.trim()
            }
        }
    }

    suspend fun saveVn2000Config(config: Vn2000Configuration) {
        context.surveyDataStore.edit { prefs ->
            prefs[KEY_VN2000_JSON] = encodeVn2000(config)
        }
    }

    private fun encodeVn2000(c: Vn2000Configuration): String {
        val obj = JSONObject()
        obj.put("crsNameOrEpsg", c.crsNameOrEpsg)
        obj.put("zoneTypeDeg", c.zoneTypeDeg)
        obj.put("centralMeridianDeg", c.centralMeridianDeg)
        obj.put("scaleFactor", c.scaleFactor)
        obj.put("falseEastingM", c.falseEastingM)
        obj.put("falseNorthingM", c.falseNorthingM)
        val bw = JSONObject().apply {
            put("dx", c.datumParams.dxMeters)
            put("dy", c.datumParams.dyMeters)
            put("dz", c.datumParams.dzMeters)
            put("rx", c.datumParams.rxArcSec)
            put("ry", c.datumParams.ryArcSec)
            put("rz", c.datumParams.rzArcSec)
            put("scale", c.datumParams.scalePpm)
        }
        obj.put("datum", bw)
        c.controlPoint?.let { cp ->
            obj.put("controlPoint", JSONObject().apply {
                put("label", cp.label)
                put("lat", cp.wgs84Lat)
                put("lng", cp.wgs84Lng)
                put("e", cp.expectedEastingM)
                put("n", cp.expectedNorthingM)
                put("tol", cp.maxToleranceM)
                put("err", cp.measuredErrorM ?: Double.NaN)
                put("passed", cp.passed)
            })
        }
        return obj.toString()
    }

    private fun decodeVn2000(raw: String): Vn2000Configuration = runCatching {
        val obj = JSONObject(raw)
        val bwObj = obj.optJSONObject("datum")
        val bw = if (bwObj != null) {
            BursaWolfParams(
                dxMeters = bwObj.optDouble("dx", 0.0),
                dyMeters = bwObj.optDouble("dy", 0.0),
                dzMeters = bwObj.optDouble("dz", 0.0),
                rxArcSec = bwObj.optDouble("rx", 0.0),
                ryArcSec = bwObj.optDouble("ry", 0.0),
                rzArcSec = bwObj.optDouble("rz", 0.0),
                scalePpm = bwObj.optDouble("scale", 0.0)
            )
        } else {
            BursaWolfParams()
        }
        val cpObj = obj.optJSONObject("controlPoint")
        val cp = if (cpObj != null) {
            ControlPointCheck(
                label = cpObj.optString("label"),
                wgs84Lat = cpObj.optDouble("lat", 0.0),
                wgs84Lng = cpObj.optDouble("lng", 0.0),
                expectedEastingM = cpObj.optDouble("e", 0.0),
                expectedNorthingM = cpObj.optDouble("n", 0.0),
                maxToleranceM = cpObj.optDouble("tol", 1.0),
                measuredErrorM = cpObj.optDouble("err", Double.NaN).takeIf { !it.isNaN() },
                passed = cpObj.optBoolean("passed", false)
            )
        } else {
            null
        }
        Vn2000Configuration(
            crsNameOrEpsg = obj.optString("crsNameOrEpsg"),
            zoneTypeDeg = obj.optInt("zoneTypeDeg", 3),
            centralMeridianDeg = obj.optDouble("centralMeridianDeg", 105.75),
            scaleFactor = obj.optDouble("scaleFactor", 0.9999),
            falseEastingM = obj.optDouble("falseEastingM", 500_000.0),
            falseNorthingM = obj.optDouble("falseNorthingM", 0.0),
            datumParams = bw,
            controlPoint = cp
        )
    }.getOrDefault(Vn2000Configuration())
}
