package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.CertRepository
import com.example.service.ActiveAppTracker
import com.example.service.ActiveOperationService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.ops.CertFieldShell
import com.example.ui.ops.FieldOpsViewModel
import com.example.ui.theme.CertFieldTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        ActiveOperationService.ensureChannels(this)
        enableEdgeToEdge()
        setContent {
            CertFieldTheme {
                CertFieldApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ActiveAppTracker.setForeground(true)
    }

    override fun onStop() {
        ActiveAppTracker.setForeground(false)
        super.onStop()
    }
}

@Composable
fun CertFieldApp(authOverride: FirebaseAuth? = null) {
    val context = LocalContext.current
    val auth = remember(authOverride, context) {
        if (authOverride != null) {
            authOverride
        } else {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            Firebase.auth
        }
    }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Operator"

        key(uid) {
            val fieldOpsViewModel: FieldOpsViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        FieldOpsViewModel(
                            repository = CertRepository(db),
                            currentUserId = uid,
                            defaultDisplayName = displayName,
                        )
                    }
                },
            )

            CertFieldShell(
                viewModel = fieldOpsViewModel,
                defaultDisplayName = displayName,
                onSignedOut = {},
            )
        }
    }
}
