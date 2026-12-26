package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val distanceKm: Double,
    val fuelUsedLiters: Double,
    val avgLPer100km: Float?,
    val maxSpeedKmh: Int,
    val avgSpeedKmh: Int,
    val maxRpm: Int,
    val fuelType: String,
    val estimatedCost: Double,
    val isSimulation: Boolean,
)

@Entity(
    tableName = "route_points",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["tripId"])],
)
data class RoutePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tripId: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val speedKmh: Int,
    val rpm: Int,
    val instantLPer100km: Float?,
    val fuelFlowLph: Float?,
    val timestampMs: Long,
)
