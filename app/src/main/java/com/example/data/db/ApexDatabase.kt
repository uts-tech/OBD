package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VehicleEntity::class,
        TripEntity::class,
        RoutePointEntity::class,
        FuelUpEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun vehicleDao(): VehicleDao
    abstract fun fuelUpDao(): FuelUpDao

    companion object {
        @Volatile
        private var INSTANCE: ApexDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vehicles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `make` TEXT NOT NULL,
                        `model` TEXT NOT NULL,
                        `year` INTEGER,
                        `vin` TEXT NOT NULL,
                        `fuelType` TEXT NOT NULL,
                        `engineDisplacementL` REAL NOT NULL,
                        `tankCapacityL` REAL NOT NULL,
                        `volumetricEfficiencyPct` INTEGER NOT NULL,
                        `fuelTrimFactor` REAL NOT NULL,
                        `redlineRpm` INTEGER NOT NULL,
                        `shiftLightRpm` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `trips` ADD COLUMN `vehicleName` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `vehicles` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'CAR'")
                db.execSQL("ALTER TABLE `trips` ADD COLUMN `vehicleId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fuel_ups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `vehicleId` INTEGER NOT NULL,
                        `vehicleName` TEXT NOT NULL,
                        `fuelType` TEXT NOT NULL,
                        `liters` REAL NOT NULL,
                        `pricePerLiter` REAL NOT NULL,
                        `totalCost` REAL NOT NULL,
                        `odometerKm` REAL NOT NULL,
                        `isFullTank` INTEGER NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `stationNote` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fuel_ups_vehicleId` ON `fuel_ups` (`vehicleId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fuel_ups_timestampMs` ON `fuel_ups` (`timestampMs`)")
            }
        }

        fun getInstance(context: Context): ApexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexDatabase::class.java,
                    "apex_obd_trips.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
