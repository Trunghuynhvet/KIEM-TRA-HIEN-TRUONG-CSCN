package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SurveyDao {
    // Projects
    @Query("SELECT * FROM survey_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<SurveyProjectEntity>>

    @Query("SELECT * FROM survey_projects WHERE id = :projectId LIMIT 1")
    fun observeProject(projectId: String): Flow<SurveyProjectEntity?>

    @Query("SELECT * FROM survey_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): SurveyProjectEntity?

    @Query("SELECT * FROM survey_projects WHERE isSample = 1 ORDER BY createdAt DESC")
    suspend fun getSampleProjects(): List<SurveyProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: SurveyProjectEntity)

    @Query("DELETE FROM survey_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    // Layers
    @Query("SELECT * FROM survey_layers WHERE projectId = :projectId ORDER BY displayOrder ASC")
    fun observeLayers(projectId: String): Flow<List<SurveyLayerEntity>>

    @Query("SELECT * FROM survey_layers WHERE projectId = :projectId")
    suspend fun getLayersSync(projectId: String): List<SurveyLayerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLayers(layers: List<SurveyLayerEntity>)

    @Query("UPDATE survey_layers SET visible = :visible WHERE id = :layerRowId")
    suspend fun setLayerVisibility(layerRowId: String, visible: Boolean)

    // Features
    @Query("SELECT * FROM survey_features WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeFeatures(projectId: String): Flow<List<SurveyFeatureEntity>>

    @Query("SELECT * FROM survey_features WHERE projectId = :projectId")
    suspend fun getFeaturesSync(projectId: String): List<SurveyFeatureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeatures(features: List<SurveyFeatureEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeature(feature: SurveyFeatureEntity)

    @Query("DELETE FROM survey_features WHERE projectId = :projectId AND featureId = :featureId")
    suspend fun deleteFeature(projectId: String, featureId: String)

    @Transaction
    suspend fun saveProjectBundle(
        project: SurveyProjectEntity,
        layers: List<SurveyLayerEntity>,
        features: List<SurveyFeatureEntity>,
        profile: CscnProfileEntity?
    ) {
        upsertProject(project)
        if (layers.isNotEmpty()) upsertLayers(layers)
        if (features.isNotEmpty()) upsertFeatures(features)
        if (profile != null) upsertCscnProfile(profile)
    }

    @Transaction
    suspend fun importIntoProject(
        projectId: String,
        newLayers: List<SurveyLayerEntity>,
        newFeatures: List<SurveyFeatureEntity>,
        updatedAt: Long
    ) {
        if (newLayers.isNotEmpty()) upsertLayers(newLayers)
        if (newFeatures.isNotEmpty()) upsertFeatures(newFeatures)
        touchProject(projectId, updatedAt)
    }

    @Query("UPDATE survey_projects SET updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun touchProject(projectId: String, updatedAt: Long)

    // Track recording
    @Query("SELECT * FROM track_sessions WHERE projectId = :projectId AND state != 'IDLE' ORDER BY updatedAt DESC LIMIT 1")
    fun observeActiveTrackSession(projectId: String): Flow<TrackSessionEntity?>

    @Query("SELECT * FROM track_sessions WHERE projectId = :projectId AND state != 'IDLE' ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getActiveTrackSessionSync(projectId: String): TrackSessionEntity?

    @Query("SELECT * FROM track_samples WHERE sessionId = :sessionId ORDER BY segmentIndex ASC, timestampMs ASC")
    fun observeTrackSamples(sessionId: String): Flow<List<TrackSampleEntity>>

    @Query("SELECT * FROM track_samples WHERE sessionId = :sessionId ORDER BY segmentIndex ASC, timestampMs ASC")
    suspend fun getTrackSamplesSync(sessionId: String): List<TrackSampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackSession(session: TrackSessionEntity)

    @Insert
    suspend fun insertTrackSample(sample: TrackSampleEntity)

    @Query("DELETE FROM track_sessions WHERE id = :sessionId")
    suspend fun deleteTrackSession(sessionId: String)

    // CSCN Profile & Assessment
    @Query("SELECT * FROM cscn_profiles WHERE projectId = :projectId LIMIT 1")
    fun observeCscnProfile(projectId: String): Flow<CscnProfileEntity?>

    @Query("SELECT * FROM cscn_profiles WHERE projectId = :projectId LIMIT 1")
    suspend fun getCscnProfileSync(projectId: String): CscnProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCscnProfile(profile: CscnProfileEntity)

    @Query("SELECT * FROM cscn_source_shapes WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeCscnSourceShapes(projectId: String): Flow<List<CscnSourceShapeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCscnSourceShape(shape: CscnSourceShapeEntity)

    @Query("DELETE FROM cscn_source_shapes WHERE id = :shapeId")
    suspend fun deleteCscnSourceShape(shapeId: String)

    @Query("SELECT * FROM cscn_target_states WHERE projectId = :projectId")
    fun observeCscnTargetStates(projectId: String): Flow<List<CscnTargetStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCscnTargetState(state: CscnTargetStateEntity)
}
