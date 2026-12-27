package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudVehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "CAR",
    val make: String = "",
    val model: String = "",
    val year: Long? = null,
    val vin: String = "",
    val fuelType: String = "E20",
    val engineDisplacementL: Double = 1.5,
    val tankCapacityL: Double = 45.0,
    val volumetricEfficiencyPct: Long = 85L,
    val fuelTrimFactor: Double = 1.0,
    val redlineRpm: Long = 6500L,
    val shiftLightRpm: Long = 5800L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudFuelUp(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleKey: String = "",
    val vehicleName: String = "",
    val fuelType: String = "E20",
    val liters: Double = 0.0,
    val pricePerLiter: Double = 0.0,
    val totalCost: Double = 0.0,
    val odometerKm: Double = 0.0,
    val fullTank: Boolean = true,
    val recordedAtMs: Long = 0L,
    val stationNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudTrip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleKey: String = "",
    val vehicleName: String = "",
    val title: String = "",
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L,
    val distanceKm: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val avgLPer100km: Double? = null,
    val maxSpeedKmh: Long = 0L,
    val maxRpm: Long = 0L,
    val fuelType: String = "E20",
    val estimatedCost: Double = 0.0,
    val simulation: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
