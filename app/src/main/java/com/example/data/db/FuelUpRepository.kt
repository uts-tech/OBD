package com.example.data.db

import kotlinx.coroutines.flow.Flow

class FuelUpRepository(private val fuelUpDao: FuelUpDao) {

    val allFuelUps: Flow<List<FuelUpEntity>> = fuelUpDao.observeAllFuelUps()

    fun observeForVehicle(vehicleId: Long): Flow<List<FuelUpEntity>> =
        fuelUpDao.observeFuelUpsForVehicle(vehicleId)

    suspend fun saveFuelUp(entry: FuelUpEntity): Long {
        val safeLiters = entry.liters.coerceAtLeast(0.0)
        val safePrice = entry.pricePerLiter.coerceAtLeast(0.0)
        val computedTotal = if (entry.totalCost > 0.0) entry.totalCost else safeLiters * safePrice
        val normalized = entry.copy(
            liters = safeLiters,
            pricePerLiter = safePrice,
            totalCost = computedTotal,
            odometerKm = entry.odometerKm.coerceAtLeast(0.0),
            stationNote = entry.stationNote.trim(),
            vehicleName = entry.vehicleName.trim().ifBlank { "General" },
        )
        return if (normalized.id > 0L) {
            fuelUpDao.updateFuelUp(normalized)
            normalized.id
        } else {
            fuelUpDao.insertFuelUp(normalized)
        }
    }

    suspend fun deleteFuelUp(id: Long) {
        fuelUpDao.deleteFuelUp(id)
    }
}
