package com.example

import android.app.Application
import com.example.data.local.AppPreferences
import com.example.data.local.SurveyDatabase
import com.example.data.local.SurveyRepository
import com.example.data.remote.PlacesSearchService
import org.maplibre.android.MapLibre

class BandoSurveyApp : Application() {
    val database: SurveyDatabase by lazy { SurveyDatabase.getInstance(this) }
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val repository: SurveyRepository by lazy {
        SurveyRepository(
            context = this,
            dao = database.surveyDao(),
            preferences = preferences
        )
    }
    val placesService: PlacesSearchService by lazy { PlacesSearchService(this) }

    override fun onCreate() {
        super.onCreate()
        runCatching { MapLibre.getInstance(this) }
    }
}
