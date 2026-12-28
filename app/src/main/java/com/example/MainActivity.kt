package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.CloudSyncRepository
import com.example.ui.ApexObdApp
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutFromFirebase
import com.example.ui.theme.ApexObdTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.ObdViewModel
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    trySend(currentUser)
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val isFirebaseReady = remember { FirebaseApp.getApps(this@MainActivity).isNotEmpty() }
            val obdViewModel: ObdViewModel = viewModel()
            val preferences by obdViewModel.preferences.collectAsStateWithLifecycle()

            ApexObdTheme(themeMode = preferences.themeMode) {
                if (!isFirebaseReady) {
                    ApexObdApp(
                        viewModel = obdViewModel,
                        userDisplayName = "Local Mode",
                        cloudSummaryState = CloudUiState.Error(
                            "Firebase is not configured in this APK. Add GOOGLE_SERVICES_JSON in GitHub Actions secrets and rebuild to enable Google Sign-In, cloud sync, and AI diagnostics."
                        ),
                    )
                } else {
                    val authFlow = remember { Firebase.auth.authStateFlow() }
                    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
                    val user = currentUser
                    if (user == null) {
                        AuthScreen(onAuthSuccess = {})
                    } else {
                        key(user.uid) {
                            val context = LocalContext.current
                            val scope = rememberCoroutineScope()
                            val credentialManager = remember(context) { CredentialManager.create(context) }
                            val displayName = remember(user.uid, user.displayName, user.email) {
                                user.displayName.orEmpty().ifBlank { user.email?.substringBefore('@') ?: "Driver" }
                            }
                            val cloudViewModel: CloudSyncViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(
                                            app.getString(R.string.firestore_database_id)
                                        )
                                        CloudSyncViewModel(
                                            repository = CloudSyncRepository(db),
                                            currentUserId = user.uid,
                                            displayName = displayName,
                                        )
                                    }
                                },
                            )
                            val cloudSummaryState by cloudViewModel.cloudSummaryState.collectAsStateWithLifecycle()
                            val syncActionState by cloudViewModel.syncActionState.collectAsStateWithLifecycle()

                            ApexObdApp(
                                viewModel = obdViewModel,
                                userDisplayName = displayName,
                                cloudSummaryState = cloudSummaryState,
                                syncActionState = syncActionState,
                                onSyncNow = cloudViewModel::syncAllNow,
                                onSignOut = {
                                    signOutFromFirebase(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
