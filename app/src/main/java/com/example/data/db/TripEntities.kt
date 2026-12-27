package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "vehicles")
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    val vin: String = "",
    val category: String = "CAR", // CAR or TWO_WHEELER
    val fuelType: String = "E20",
    val engineDisplacementL: Float = 2.0f,
    val tankCapacityL: Float = 50f,
    val volumetricEfficiencyPct: Int = 82,
    val fuelTrimFactor: Float = 1.0f,
    val redlineRpm: Int = 6500,
    val shiftLightRpm: Int = 5800,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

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
    val vehicleName: String = "",
    val vehicleId: Long = 0L,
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

@Entity(
    tableName = "fuel_ups",
    indices = [Index(value = ["vehicleId"]), Index(value = ["timestampMs"])],
)
data class FuelUpEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val vehicleId: Long,
    val vehicleName: String,
    val fuelType: String,
    val liters: Double,
    val pricePerLiter: Double,
    val totalCost: Double,
    val odometerKm: Double,
    val isFullTank: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
    val stationNote: String = "",
)
