package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FuelUpDao {

    @Query("SELECT * FROM fuel_ups ORDER BY timestampMs DESC, odometerKm DESC")
    fun observeAllFuelUps(): Flow<List<FuelUpEntity>>

    @Query("SELECT * FROM fuel_ups WHERE vehicleId = :vehicleId ORDER BY timestampMs DESC, odometerKm DESC")
    fun observeFuelUpsForVehicle(vehicleId: Long): Flow<List<FuelUpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFuelUp(entry: FuelUpEntity): Long

    @Update
    suspend fun updateFuelUp(entry: FuelUpEntity)

    @Query("DELETE FROM fuel_ups WHERE id = :id")
    suspend fun deleteFuelUp(id: Long)
}
