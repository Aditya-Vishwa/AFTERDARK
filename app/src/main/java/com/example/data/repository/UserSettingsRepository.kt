package com.example.data.repository

import com.example.core.config.AppConfig
import com.example.core.error.OperationType
import com.example.core.error.handleFirestoreError
import com.example.data.model.GeminiConnectionStatus
import com.example.data.model.UserAiSettings
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

/**
 * Manages non-sensitive user profile and Gemini connection metadata in Firestore.
 * Uses strictly the provisioned named database ID injected via AppContainer.
 * Raw Gemini API keys are NEVER written to or read from Firestore.
 */
class UserSettingsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val safeName = user.displayName?.trim()?.take(80).orEmpty().ifBlank { "Storyteller" }
            val safeEmail = user.email?.trim()?.take(160).orEmpty()
            val safePhoto = user.photoUrl?.toString()?.take(500)

            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safePhoto != null) {
                    updates["photoUrl"] = safePhoto
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAiSettings(): Flow<UserAiSettings> = flow {
        val uid = requireUserId()
        val path = "user_ai_settings/$uid"
        emitAll(
            db.collection("user_ai_settings").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserAiSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserAiSettings(id = uid, userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getAiSettingsOnce(): Result<UserAiSettings> {
        var path = "user_ai_settings/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "user_ai_settings/$uid"
            val snapshot = db.collection("user_ai_settings").document(uid).get().await()
            val settings = snapshot.toObject(
                UserAiSettings::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserAiSettings(id = uid, userId = uid)
            Result.success(settings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Persists only the user's preferred Gemini model choice.
     * Creates the initial disconnected metadata doc if none exists yet.
     */
    suspend fun updateSelectedModel(modelId: String): Result<Unit> {
        val validModel = AppConfig.SUPPORTED_MODELS.firstOrNull { it.id == modelId }?.id
            ?: return Result.failure(IllegalArgumentException("Unsupported Gemini model."))
        var path = "user_ai_settings/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "user_ai_settings/$uid"
            val docRef = db.collection("user_ai_settings").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "connected" to false,
                    "status" to GeminiConnectionStatus.DISCONNECTED.wireValue,
                    "selectedModel" to validModel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "selectedModel" to validModel,
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun getUserProfile(): Result<UserProfile?> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val snap = db.collection("users").document(uid).get().await()
            Result.success(
                snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }
}
