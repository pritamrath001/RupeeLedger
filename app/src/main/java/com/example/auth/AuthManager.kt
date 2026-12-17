package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.Patterns
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun formatGoogleAuthError(e: Exception): String {
    val raw = e.localizedMessage.orEmpty()
    val lower = raw.lowercase()
    return when {
        raw.contains("28444") || lower.contains("developer console") || lower.contains("reauth failed") ->
            "Google Sign-In setup incomplete in Firebase: add this app's SHA-1 fingerprint in Firebase Console → Project Settings, then update google-services.json (or use Email & Password below)."
        lower.contains("no credential") || lower.contains("cannot find a matching credential") ->
            "No Google account available on this device or SHA-1 is not registered in Firebase Console. Add a Google account in device Settings or use Email & Password below."
        lower.contains("network") ->
            "Network error. Please check your internet connection and try again."
        else -> raw.ifBlank { "Google Sign-In failed. Please try again." }
    }
}

private fun formatEmailAuthError(e: Exception): String {
    if (e is FirebaseAuthException) {
        return when (e.errorCode) {
            "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                "Incorrect email or password. Please check and try again."
            "ERROR_USER_NOT_FOUND" ->
                "No account found for this email. Switch to Create Account to register."
            "ERROR_EMAIL_ALREADY_IN_USE" ->
                "An account already exists with this email. Switch to Sign In."
            "ERROR_WEAK_PASSWORD" ->
                "Password is too weak. Use at least 6 characters."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/Password sign-in is disabled in Firebase Console. Enable it in Build → Authentication → Sign-in method."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            else -> e.localizedMessage ?: "Authentication failed (${e.errorCode})."
        }
    }
    return e.localizedMessage ?: "Authentication failed. Please try again."
}

/**
 * Silent auto sign-in using GetGoogleIdOption (one credential option per request).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity() ?: run {
                onUnauthenticated()
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption, with a secondary
 * GetGoogleIdOption (unfiltered) fallback if the primary picker cannot find a credential.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In is not configured yet in google-services.json. Enable Google Sign-In & add SHA-1 in Firebase Console, then update google-services.json.")
        return
    }

    scope.launch {
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Unable to resolve activity context for Google Sign-In")
            return@launch
        }

        // Primary: explicit Sign in with Google button flow
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        try {
            val cred = credentialManager.getCredential(activity, primaryRequest).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
                return@launch
            } else {
                onAuthError("Unexpected credential type received")
                return@launch
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
            return@launch
        } catch (primaryErr: Exception) {
            Log.w(AUTH_TAG, "Primary GetSignInWithGoogleOption failed, trying GetGoogleIdOption fallback", primaryErr)
            // Secondary fallback: unfiltered GetGoogleIdOption (one credential option per request)
            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            try {
                val cred = credentialManager.getCredential(activity, fallbackRequest).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onAuthError(formatGoogleAuthError(primaryErr))
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(AUTH_TAG, "Google Sign-In fallback cancelled: ${e.message}", e)
                onAuthCancelled()
            } catch (fallbackErr: Exception) {
                Log.e(AUTH_TAG, "Google Sign-In failed on both primary and fallback", fallbackErr)
                onAuthError(formatGoogleAuthError(primaryErr))
            }
        }
    }
}

/**
 * Firebase Email + Password Sign-In or Registration.
 */
fun onEmailPasswordAuthClicked(
    emailRaw: String,
    passwordRaw: String,
    isCreateAccount: Boolean,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val email = emailRaw.trim()
    val password = passwordRaw.trim()
    if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.length < 6) {
        onAuthError("Password must be at least 6 characters.")
        return
    }
    scope.launch {
        try {
            if (isCreateAccount) {
                Firebase.auth.createUserWithEmailAndPassword(email, password).await()
            } else {
                Firebase.auth.signInWithEmailAndPassword(email, password).await()
            }
            onAuthSuccess()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Email/Password auth failed", e)
            onAuthError(formatEmailAuthError(e))
        }
    }
}

/**
 * Sends a Firebase password reset link to the provided email address.
 */
fun onPasswordResetClicked(
    emailRaw: String,
    scope: CoroutineScope,
    onResetSent: (String) -> Unit,
    onResetError: (String) -> Unit
) {
    val email = emailRaw.trim()
    if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
        onResetError("Enter your valid email address first to reset your password.")
        return
    }
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(email).await()
            onResetSent("Password reset link sent to $email. Please check your inbox.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Password reset failed", e)
            onResetError(formatEmailAuthError(e))
        }
    }
}

/**
 * Safe sign-out wrapping credential clearing in NonCancellable before Firebase.auth.signOut().
 */
fun performSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
