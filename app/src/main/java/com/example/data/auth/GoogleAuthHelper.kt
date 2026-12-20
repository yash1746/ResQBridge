package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface GoogleAuthResult {
    data class Success(
        val uid: String,
        val email: String,
        val displayName: String,
        val idToken: String,
        val viaFirebase: Boolean
    ) : GoogleAuthResult

    data object Cancelled : GoogleAuthResult
    data class NotConfigured(val message: String) : GoogleAuthResult
    data class Error(val message: String) : GoogleAuthResult
}

/**
 * Handles Google Sign-In via Android Credential Manager and exchanges the ID token
 * with Firebase Auth whenever google-services.json initializes FirebaseApp.
 */
object GoogleAuthHelper {

    fun resolveWebClientId(context: Context): String? {
        val fromEnv = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (fromEnv.isNotBlank()) return fromEnv

        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId != 0) {
            val fromRes = runCatching { context.getString(resId).trim() }.getOrNull()
            if (!fromRes.isNullOrBlank()) return fromRes
        }
        return null
    }

    fun isConfigured(context: Context): Boolean = resolveWebClientId(context) != null

    suspend fun signIn(context: Context): GoogleAuthResult {
        val activity = context.findActivity()
            ?: return GoogleAuthResult.Error("Unable to open Google Sign-In without an active screen.")

        val serverClientId = resolveWebClientId(activity)
            ?: return GoogleAuthResult.NotConfigured(
                "Google Sign-In is not configured yet. Add app/google-services.json from Firebase Console " +
                    "or set GOOGLE_WEB_CLIENT_ID in .env (with your SHA-1 fingerprint registered)."
            )

        val credentialManager = CredentialManager.create(activity)
        val nonce = generateNonce()

        val credentialResponse = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(serverClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setNonce(nonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            credentialManager.getCredential(
                context = activity,
                request = request
            )
        } catch (_: GetCredentialCancellationException) {
            return GoogleAuthResult.Cancelled
        } catch (_: NoCredentialException) {
            // Fallback to explicit Sign In with Google button flow when no cached credential matches
            try {
                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
                    .setNonce(nonce)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()
                credentialManager.getCredential(
                    context = activity,
                    request = fallbackRequest
                )
            } catch (_: GetCredentialCancellationException) {
                return GoogleAuthResult.Cancelled
            } catch (_: NoCredentialException) {
                return GoogleAuthResult.Error(
                    "No Google account is available on this device. Add a Google account in Settings and try again."
                )
            } catch (e: GetCredentialException) {
                return GoogleAuthResult.Error(
                    e.localizedMessage ?: "Google Sign-In failed. Please try again."
                )
            }
        } catch (e: GetCredentialException) {
            return GoogleAuthResult.Error(
                e.localizedMessage ?: "Google Sign-In failed. Please try again."
            )
        }

        val credential = credentialResponse.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleAuthResult.Error("Received an unsupported credential type from Google.")
        }

        val googleIdTokenCredential = try {
            GoogleIdTokenCredential.createFrom(credential.data)
        } catch (e: GoogleIdTokenParsingException) {
            return GoogleAuthResult.Error(
                e.localizedMessage ?: "Could not parse Google ID token."
            )
        }

        val idToken = googleIdTokenCredential.idToken
        val fallbackEmail = googleIdTokenCredential.id.trim()
        val fallbackName = googleIdTokenCredential.displayName.orEmpty().trim()

        if (FirebaseApp.getApps(activity).isNotEmpty()) {
            return try {
                val firebaseUser = signInToFirebase(idToken)
                val email = firebaseUser?.email?.trim()?.takeIf { it.isNotBlank() } ?: fallbackEmail
                if (email.isBlank()) {
                    return GoogleAuthResult.Error("Google account did not return an email address.")
                }
                val name = firebaseUser?.displayName?.trim()?.takeIf { it.isNotBlank() }
                    ?: fallbackName.ifBlank { email.substringBefore('@') }
                val uid = firebaseUser?.uid.orEmpty()
                GoogleAuthResult.Success(
                    uid = uid,
                    email = email,
                    displayName = name,
                    idToken = idToken,
                    viaFirebase = true
                )
            } catch (e: Exception) {
                GoogleAuthResult.Error(
                    e.localizedMessage ?: "Firebase authentication failed. Verify Google Sign-In is enabled in Firebase Console."
                )
            }
        }

        if (fallbackEmail.isBlank()) {
            return GoogleAuthResult.Error("Google account did not return an email address.")
        }
        val uid = extractSubjectFromIdToken(idToken).orEmpty()
        return GoogleAuthResult.Success(
            uid = uid,
            email = fallbackEmail,
            displayName = fallbackName.ifBlank { fallbackEmail.substringBefore('@') },
            idToken = idToken,
            viaFirebase = false
        )
    }

    suspend fun signOut(context: Context) {
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    private suspend fun signInToFirebase(idToken: String) =
        suspendCancellableCoroutine { cont ->
            val authCredential = GoogleAuthProvider.getCredential(idToken, null)
            FirebaseAuth.getInstance()
                .signInWithCredential(authCredential)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.user)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }

    private fun extractSubjectFromIdToken(idToken: String): String? {
        return runCatching {
            val parts = idToken.split('.')
            if (parts.size < 2) return null
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            json.optString("sub").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
