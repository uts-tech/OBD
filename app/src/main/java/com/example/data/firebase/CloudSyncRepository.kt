package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.db.FuelUpEntity
import com.example.data.db.TripEntity
import com.example.data.db.VehicleEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeVehicles(userId: String): Flow<List<CloudVehicle>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/vehicles"
        emitAll(
            userDoc(userId).collection("vehicles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVehicle::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFuelUps(userId: String): Flow<List<CloudFuelUp>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/fuel_ups"
        emitAll(
            userDoc(userId).collection("fuel_ups")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudFuelUp::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTrips(userId: String): Flow<List<CloudTrip>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/trips"
        emitAll(
            userDoc(userId).collection("trips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTrip::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val safeName = displayName.trim().ifEmpty { "Driver" }.take(120)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertVehicle(vehicle: VehicleEntity): Result<Unit> {
        var path = "users/unauthenticated/vehicles"
        return try {
            val uid = requireUserId()
            val docId = "v_${vehicle.id}"
            val ref = userDoc(uid).collection("vehicles").document(docId)
            path = ref.path

            val safeCategory = if (vehicle.category == "TWO_WHEELER") "TWO_WHEELER" else "CAR"
            val fields = mutableMapOf<String, Any>(
                "name" to vehicle.name.trim().ifEmpty { "Vehicle" }.take(80),
                "category" to safeCategory,
                "make" to vehicle.make.trim().take(60),
                "model" to vehicle.model.trim().take(60),
                "vin" to vehicle.vin.trim().take(32),
                "fuelType" to vehicle.fuelType.trim().ifEmpty { "E20" }.take(32),
                "engineDisplacementL" to vehicle.engineDisplacementL.toDouble().coerceIn(0.04, 12.0),
                "tankCapacityL" to vehicle.tankCapacityL.toDouble().coerceIn(1.0, 250.0),
                "volumetricEfficiencyPct" to vehicle.volumetricEfficiencyPct.coerceIn(30, 130).toLong(),
                "fuelTrimFactor" to vehicle.fuelTrimFactor.toDouble().coerceIn(0.5, 1.5),
                "redlineRpm" to vehicle.redlineRpm.coerceIn(2000, 18000).toLong(),
                "shiftLightRpm" to vehicle.shiftLightRpm.coerceIn(1500, 18000).toLong(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                vehicle.year?.let { put("year", it.coerceIn(1950, 2100).toLong()) }
            }

            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertFuelUp(entry: FuelUpEntity): Result<Unit> {
        var path = "users/unauthenticated/fuel_ups"
        return try {
            val uid = requireUserId()
            val docId = "f_${entry.id}"
            val ref = userDoc(uid).collection("fuel_ups").document(docId)
            path = ref.path
            val safeLiters = entry.liters.coerceIn(0.01, 500.0)
            val fields = mutableMapOf<String, Any>(
                "vehicleKey" to "v_${entry.vehicleId}",
                "vehicleName" to entry.vehicleName.trim().take(80),
                "fuelType" to entry.fuelType.trim().ifEmpty { "E20" }.take(32),
                "liters" to safeLiters,
                "pricePerLiter" to entry.pricePerLiter.coerceIn(0.0, 5000.0),
                "totalCost" to entry.totalCost.coerceIn(0.0, 500000.0),
                "odometerKm" to entry.odometerKm.coerceIn(0.0, 5000000.0),
                "fullTank" to entry.isFullTank,
                "recordedAtMs" to entry.timestampMs.coerceAtLeast(0L),
                "stationNote" to entry.stationNote.trim().take(200),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertTrip(trip: TripEntity): Result<Unit> {
        var path = "users/unauthenticated/trips"
        return try {
            val uid = requireUserId()
            val docId = "t_${trip.id}"
            val ref = userDoc(uid).collection("trips").document(docId)
            path = ref.path
            val safeStart = trip.startTimeMs.coerceAtLeast(0L)
            val safeEnd = trip.endTimeMs.coerceAtLeast(safeStart)
            val fields = mutableMapOf<String, Any>(
                "vehicleKey" to "v_${trip.vehicleId}",
                "vehicleName" to trip.vehicleName.trim().take(80),
                "title" to trip.title.trim().ifEmpty { "Trip" }.take(120),
                "startTimeMs" to safeStart,
                "endTimeMs" to safeEnd,
                "distanceKm" to trip.distanceKm.coerceIn(0.0, 50000.0),
                "fuelUsedLiters" to trip.fuelUsedLiters.coerceIn(0.0, 5000.0),
                "maxSpeedKmh" to trip.maxSpeedKmh.coerceIn(0, 500).toLong(),
                "maxRpm" to trip.maxRpm.coerceIn(0, 20000).toLong(),
                "fuelType" to trip.fuelType.trim().ifEmpty { "E20" }.take(32),
                "estimatedCost" to trip.estimatedCost.coerceIn(0.0, 500000.0),
                "simulation" to trip.isSimulation,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                trip.avgLPer100km?.let { put("avgLPer100km", it.toDouble().coerceIn(0.0, 200.0)) }
            }

            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
