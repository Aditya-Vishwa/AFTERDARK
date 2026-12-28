package com.example.di

import android.content.Context
import com.example.R
import com.example.core.datastore.PreferencesManager
import com.example.core.network.NetworkModule
import com.example.data.local.AfterdarkDatabase
import com.example.data.repository.AuthRepository
import com.example.data.repository.GeminiConnectionRepository
import com.example.data.repository.UserSettingsRepository
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Lightweight manual dependency injection container scoped to the app process.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    // Always bind Firestore strictly to the provisioned named database ID.
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    val preferencesManager: PreferencesManager by lazy {
        PreferencesManager(appContext)
    }

    val localDatabase: AfterdarkDatabase by lazy {
        AfterdarkDatabase.create(appContext)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository()
    }

    val userSettingsRepository: UserSettingsRepository by lazy {
        UserSettingsRepository(db = firestore)
    }

    val geminiConnectionRepository: GeminiConnectionRepository by lazy {
        GeminiConnectionRepository(
            authRepository = authRepository,
            apiServiceProvider = { NetworkModule.createApiService() }
        )
    }
}
