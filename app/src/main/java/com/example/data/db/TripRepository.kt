package com.example.data.db

import com.example.data.model.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TripRepository(private val tripDao: TripDao) {

    val allTrips: Flow<List<TripEntity>> = tripDao.observeAllTrips()

    fun observeRoutePoints(tripId: Long): Flow<List<GeoPoint>> {
        return tripDao.observePointsForTrip(tripId).map { list ->
            list.map { e ->
                GeoPoint(
                    latitude = e.latitude,
                    longitude = e.longitude,
                    altitudeM = e.altitudeM,
                    speedKmh = e.speedKmh,
                    rpm = e.rpm,
                    instantLPer100km = e.instantLPer100km,
                    fuelFlowLph = e.fuelFlowLph,
                    timestampMs = e.timestampMs,
                )
            }
        }
    }

    suspend fun saveCompletedTrip(
        startTimeMs: Long,
        endTimeMs: Long,
        distanceKm: Double,
        fuelUsedLiters: Double,
        avgLPer100km: Float?,
        maxSpeedKmh: Int,
        maxRpm: Int,
        fuelType: String,
        estimatedCost: Double,
        isSimulation: Boolean,
        vehicleId: Long = 0L,
        vehicleName: String = "",
        points: List<GeoPoint>,
    ): Long {
        val durationHours = ((endTimeMs - startTimeMs).coerceAtLeast(1000L)) / 3_600_000.0
        val avgSpeed = if (durationHours > 0.0) (distanceKm / durationHours).toInt().coerceIn(0, 350) else 0
        val dateLabel = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(startTimeMs))
        val prefix = when {
            isSimulation -> "Sim Drive"
            vehicleName.isNotBlank() -> vehicleName
            else -> "Drive"
        }
        val title = "$prefix · $dateLabel"

        val tripId = tripDao.insertTrip(
            TripEntity(
                title = title,
                startTimeMs = startTimeMs,
                endTimeMs = endTimeMs,
                distanceKm = distanceKm,
                fuelUsedLiters = fuelUsedLiters,
                avgLPer100km = avgLPer100km,
                maxSpeedKmh = maxSpeedKmh,
                avgSpeedKmh = avgSpeed,
                maxRpm = maxRpm,
                fuelType = fuelType,
                estimatedCost = estimatedCost,
                isSimulation = isSimulation,
                vehicleId = vehicleId,
                vehicleName = vehicleName,
            )
        )

        if (points.isNotEmpty()) {
            tripDao.insertPoints(
                points.map { p ->
                    RoutePointEntity(
                        tripId = tripId,
                        latitude = p.latitude,
                        longitude = p.longitude,
                        altitudeM = p.altitudeM,
                        speedKmh = p.speedKmh,
                        rpm = p.rpm,
                        instantLPer100km = p.instantLPer100km,
                        fuelFlowLph = p.fuelFlowLph,
                        timestampMs = p.timestampMs,
                    )
                }
            )
        }
        return tripId
    }

    suspend fun deleteTrip(tripId: Long) {
        tripDao.deleteTrip(tripId)
    }
}
