package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult
    data object Cancelled : AuthResult
    data object NoSavedCredential : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Unwraps ContextWrapper (e.g. Compose Dialog/BottomSheet ContextThemeWrapper) to find the host Activity.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class AuthRepository(
    private val firebaseAuth: FirebaseAuth = Firebase.auth
) {
    val currentUser: FirebaseUser?
        get() = firebaseAuth.currentUser

    fun addAuthStateListener(listener: FirebaseAuth.AuthStateListener) {
        firebaseAuth.addAuthStateListener(listener)
    }

    fun removeAuthStateListener(listener: FirebaseAuth.AuthStateListener) {
        firebaseAuth.removeAuthStateListener(listener)
    }

    /**
     * Fetches a valid Firebase ID token to authenticate HTTPS calls to the Cloud Run backend.
     */
    suspend fun getIdToken(forceRefresh: Boolean = false): Result<String> {
        return try {
            val user = firebaseAuth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in."))
            val token = user.getIdToken(forceRefresh).await().token
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("Unable to retrieve authentication token."))
            } else {
                Result.success(token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Silent startup auto sign-in using GetGoogleIdOption (one option per request for API 36 safety).
     */
    suspend fun attemptSilentSignIn(context: Context): AuthResult {
        firebaseAuth.currentUser?.let { return AuthResult.Success(it) }
        val activity = context.findActivity() ?: return AuthResult.NoSavedCredential
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return AuthResult.NoSavedCredential
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            exchangeGoogleCredential(credential, context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            AuthResult.NoSavedCredential
        } catch (_: Exception) {
            AuthResult.NoSavedCredential
        }
    }

    /**
     * Interactive Google Sign-In flow using GetSignInWithGoogleOption exclusively.
     */
    suspend fun signInWithGoogle(context: Context): AuthResult {
        val activity = context.findActivity()
            ?: return AuthResult.Error(context.getString(R.string.auth_error_no_activity))
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return AuthResult.Error(context.getString(R.string.auth_error_missing_config))
        }
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            exchangeGoogleCredential(credential, context)
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            AuthResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            AuthResult.Error(e.localizedMessage ?: "Sign-in failed. Please try again.")
        }
    }

    private suspend fun exchangeGoogleCredential(
        credential: androidx.credentials.Credential,
        context: Context
    ): AuthResult {
        return if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val result = firebaseAuth
                .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                .await()
            val user = result.user
            if (user != null) {
                AuthResult.Success(user)
            } else {
                AuthResult.Error("Authentication completed without a user profile.")
            }
        } else {
            AuthResult.Error(context.getString(R.string.auth_error_unexpected_credential))
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                firebaseAuth.signOut()
            }
        }
    }
}
