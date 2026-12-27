package com.example.data.db

import kotlinx.coroutines.flow.Flow

class VehicleRepository(private val vehicleDao: VehicleDao) {

    val allVehicles: Flow<List<VehicleEntity>> = vehicleDao.observeAllVehicles()

    suspend fun findByVin(vin: String): VehicleEntity? {
        if (vin.isBlank()) return null
        return vehicleDao.findByVin(vin.trim())
    }

    suspend fun saveVehicle(vehicle: VehicleEntity): Long {
        val normalized = vehicle.copy(
            name = vehicle.name.trim().ifBlank {
                listOfNotNull(vehicle.year?.toString(), vehicle.make.trim().ifBlank { null }, vehicle.model.trim().ifBlank { null })
                    .joinToString(" ")
                    .ifBlank { "My Vehicle" }
            },
            vin = vehicle.vin.trim().uppercase(),
            updatedAtMs = System.currentTimeMillis(),
        )
        return if (normalized.id > 0L) {
            vehicleDao.updateVehicle(normalized)
            normalized.id
        } else {
            vehicleDao.insertVehicle(normalized)
        }
    }

    suspend fun deleteVehicle(vehicleId: Long) {
        vehicleDao.deleteVehicle(vehicleId)
    }
}
