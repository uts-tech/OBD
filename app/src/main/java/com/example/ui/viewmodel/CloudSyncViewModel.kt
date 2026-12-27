package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.FuelUpEntity
import com.example.data.db.TripEntity
import com.example.data.db.VehicleEntity
import com.example.data.firebase.CloudFuelUp
import com.example.data.firebase.CloudSyncRepository
import com.example.data.firebase.CloudTrip
import com.example.data.firebase.CloudVehicle
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class CloudSyncSummary(
    val vehicleCount: Int = 0,
    val fuelUpCount: Int = 0,
    val tripCount: Int = 0,
)

sealed interface SyncActionState {
    data object Idle : SyncActionState
    data object Syncing : SyncActionState
    data class Synced(val message: String) : SyncActionState
    data class Error(val message: String) : SyncActionState
}

class CloudSyncViewModel(
    private val repository: CloudSyncRepository,
    private val currentUserId: String,
    private val displayName: String,
) : ViewModel() {

    val cloudSummaryState: StateFlow<CloudUiState<CloudSyncSummary>> = combine(
        repository.observeVehicles(currentUserId),
        repository.observeFuelUps(currentUserId),
        repository.observeTrips(currentUserId),
    ) { vehicles: List<CloudVehicle>, fuelUps: List<CloudFuelUp>, trips: List<CloudTrip> ->
        CloudUiState.Success(
            CloudSyncSummary(
                vehicleCount = vehicles.size,
                fuelUpCount = fuelUps.size,
                tripCount = trips.size,
            )
        ) as CloudUiState<CloudSyncSummary>
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing cloud sync summary", rootError)
        emit(CloudUiState.Error(rootError.message ?: "Unable to read cloud backup status."))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CloudUiState.Loading,
    )

    private val _syncActionState = MutableStateFlow<SyncActionState>(SyncActionState.Idle)
    val syncActionState: StateFlow<SyncActionState> = _syncActionState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(displayName)
        }
    }

    fun syncAllNow(
        vehicles: List<VehicleEntity>,
        fuelUps: List<FuelUpEntity>,
        trips: List<TripEntity>,
    ) {
        if (_syncActionState.value is SyncActionState.Syncing) return
        viewModelScope.launch {
            _syncActionState.value = SyncActionState.Syncing
            var failedMessage: String? = null
            var pushedCount = 0

            val profileRes = repository.ensureUserProfile(displayName)
            if (profileRes.isFailure) {
                failedMessage = profileRes.exceptionOrNull()?.localizedMessage ?: "Failed to update profile."
            }

            if (failedMessage == null) {
                for (v in vehicles) {
                    val res = repository.upsertVehicle(v)
                    if (res.isFailure) {
                        failedMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to sync vehicle ${v.name}."
                        break
                    }
                    pushedCount++
                }
            }
            if (failedMessage == null) {
                for (f in fuelUps) {
                    val res = repository.upsertFuelUp(f)
                    if (res.isFailure) {
                        failedMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to sync fuel log."
                        break
                    }
                    pushedCount++
                }
            }
            if (failedMessage == null) {
                for (t in trips) {
                    val res = repository.upsertTrip(t)
                    if (res.isFailure) {
                        failedMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to sync trip ${t.title}."
                        break
                    }
                    pushedCount++
                }
            }

            _syncActionState.value = if (failedMessage != null) {
                SyncActionState.Error(failedMessage)
            } else {
                SyncActionState.Synced("Backed up $pushedCount record(s) to cloud.")
            }
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}
