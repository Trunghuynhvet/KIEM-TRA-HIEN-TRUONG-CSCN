package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "survey_projects")
data class SurveyProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val isSample: Boolean,
    val sampleSignature: String?,
    val demoMetadataJson: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "survey_layers",
    foreignKeys = [
        ForeignKey(
            entity = SurveyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class SurveyLayerEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val layerId: String,
    val name: String,
    val colorHex: String,
    val visible: Boolean,
    val displayOrder: Int
)

@Entity(
    tableName = "survey_features",
    foreignKeys = [
        ForeignKey(
            entity = SurveyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("layerId")]
)
data class SurveyFeatureEntity(
    @PrimaryKey val rowId: String, // "${projectId}::${id}" to guarantee uniqueness across projects
    val featureId: String,
    val projectId: String,
    val layerId: String,
    val featureCode: String,
    val name: String,
    val roleKey: String,
    val category: String?,
    val geometryType: String,
    val geometryJson: String,
    val propertiesJson: String,
    val boundaryConfirmed: Boolean,
    val verificationSource: String?,
    val verificationDate: String?,
    val recordCode: String?,
    val ownerId: String?,
    val ownerStatus: String?,
    val notes: String?,
    val statusLabel: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "track_sessions")
data class TrackSessionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val state: String, // IDLE, RECORDING, PAUSED
    val currentSegmentIndex: Int,
    val startedAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "track_samples",
    foreignKeys = [
        ForeignKey(
            entity = TrackSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TrackSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val segmentIndex: Int,
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float,
    val timestampMs: Long
)

@Entity(
    tableName = "cscn_profiles",
    foreignKeys = [
        ForeignKey(
            entity = SurveyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class CscnProfileEntity(
    @PrimaryKey val projectId: String,
    val facilityName: String,
    val address: String,
    val scaleKey: String,
    val applyLargeScaleRulesWhenOther: Boolean,
    val ownerCode: String,
    val surveyDate: String,
    val centerLat: Double?,
    val centerLng: Double?,
    val centerConfirmed: Boolean,
    val searchRadiusM: Int,
    val toleranceM: Double,
    val fieldIsolationNotes: String,
    val updatedAt: Long
)

@Entity(
    tableName = "cscn_source_shapes",
    foreignKeys = [
        ForeignKey(
            entity = SurveyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class CscnSourceShapeEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val roleLabel: String,
    val geometryJson: String,
    val sourceTypeKey: String,
    val verificationDate: String,
    val recordCode: String,
    val createdAt: Long
)

@Entity(
    tableName = "cscn_target_states",
    foreignKeys = [
        ForeignKey(
            entity = SurveyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class CscnTargetStateEntity(
    @PrimaryKey val rowId: String, // "${projectId}::${featureId}"
    val projectId: String,
    val featureId: String,
    val categoryKey: String,
    val address: String,
    val shapesJson: String,
    val sourceTypeKey: String,
    val verificationDate: String,
    val recordCode: String,
    val boundaryConfirmed: Boolean,
    val waterCommunityConfirmed: Boolean,
    val livestockActiveConfirmed: Boolean,
    val ownershipStatusKey: String,
    val targetOwnerCode: String,
    val fieldNotes: String,
    val includedInDossier: Boolean,
    val linkedPlaceId: String?,
    val updatedAt: Long
)
