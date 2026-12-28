package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "GoogleAuthHelper"

internal fun Context?.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

internal fun FirebaseAuth.authStateFlow(): Flow<com.google.firebase.auth.FirebaseUser?> =
    callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser)
        }
        addAuthStateListener(listener)
        awaitClose { removeAuthStateListener(listener) }
    }

private fun resolveWebClientId(context: Context): String {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return ""
    return runCatching { context.getString(resId) }.getOrDefault("")
}

suspend fun attemptSilentGoogleSignIn(context: Context): Boolean {
    val auth = Firebase.auth
    if (auth.currentUser != null) return true
    val activity = context.findActivity() ?: return false
    val serverClientId = resolveWebClientId(context)
    if (serverClientId.isBlank()) return false

    return try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(serverClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val idToken = extractGoogleIdToken(result) ?: return false
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: NoCredentialException) {
        Log.d(AUTH_TAG, "No authorized Google credential for silent sign-in")
        false
    } catch (e: GetCredentialCancellationException) {
        false
    } catch (e: GetCredentialException) {
        Log.w(AUTH_TAG, "Silent Google sign-in unavailable: ${e.message}")
        false
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "Silent Google sign-in failed", e)
        false
    }
}

suspend fun performInteractiveGoogleSignIn(context: Context): Result<Unit> {
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("Activity context required for Google Sign-In."))
    val serverClientId = resolveWebClientId(context)
    if (serverClientId.isBlank()) {
        return Result.failure(
            IllegalStateException("Google Sign-In is not configured. Add app/google-services.json with a Web OAuth client (client_type 3) and rebuild."),
        )
    }

    return try {
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val idToken = extractGoogleIdToken(result)
            ?: return Result.failure(IllegalStateException("Google ID token could not be parsed."))
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Result.failure(Exception("Sign-in cancelled."))
    } catch (e: NoCredentialException) {
        Result.failure(Exception("No Google account found on this device. Please add a Google account first."))
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "Google Sign-In credential error", e)
        Result.failure(Exception(e.localizedMessage ?: "Google Sign-In failed."))
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase credential exchange failed", e)
        Result.failure(Exception(e.localizedMessage ?: "Could not complete sign-in."))
    }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        try {
            CredentialManager.create(context.applicationContext)
                .clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(AUTH_TAG, "Failed to clear credential state", e)
        } finally {
            Firebase.auth.signOut()
        }
    }
}

private fun extractGoogleIdToken(response: GetCredentialResponse): String? {
    val credential = response.credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        return try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(AUTH_TAG, "Invalid GoogleIdTokenCredential payload", e)
            null
        }
    }
    return null
}
