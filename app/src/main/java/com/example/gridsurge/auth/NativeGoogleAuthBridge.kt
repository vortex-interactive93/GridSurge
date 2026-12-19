package com.example.gridsurge.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.auth.crypto.AuthCryptoEngine
import com.example.gridsurge.auth.model.NativeAuthState
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.network.SupabaseClientProvider
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.Google
import io.github.jan.supabase.gotrue.providers.builtin.IDToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout

class NativeGoogleAuthBridge(
    private val context: Context,
    private val profileManager: PlayerProfileManager,
    private val webServerClientId: String = "881244331647-lskfcgrkm2k11t4fop8ce1v9o2jg4lhg.apps.googleusercontent.com"
) {
    private val TAG = "NativeGoogleAuthBridge"
    private val credentialManager = CredentialManager.create(context)

    private val _authState = MutableStateFlow<NativeAuthState>(NativeAuthState.Idle)
    val authState: StateFlow<NativeAuthState> = _authState.asStateFlow()

    private tailrec fun Context.findActivity(): Activity? {
        return when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }
    }

    suspend fun launchNativeGoogleSignIn() {
        try {
            _authState.value = NativeAuthState.LaunchingSystemSheet

            val activityContext = context.findActivity() ?: context
            val noncePair = AuthCryptoEngine.generateNonce()
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Starting Google Sign-In with Activity Context: ${activityContext.javaClass.simpleName}")
            }

            // PASS 1: Attempt authorized account filter (fast 1-tap sign-in if previously authorized)
            val authorizedGoogleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webServerClientId)
                .setAutoSelectEnabled(true)
                .setNonce(noncePair.hashedNonce)
                .build()

            val pass1Request = GetCredentialRequest.Builder()
                .addCredentialOption(authorizedGoogleIdOption)
                .build()

            try {
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 1A] Pass 1: Requesting credential filtered by authorized accounts...")
                val result = withTimeout(25_000L) {
                    credentialManager.getCredential(context = activityContext, request = pass1Request)
                }
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 1B] Pass 1: Credential returned successfully!")
                processCredentialResult(result.credential, noncePair.rawNonce)
                return
            } catch (_: GetCredentialCancellationException) {
                if (BuildConfig.DEBUG) Log.d(TAG, "User backed out of Pass 1 bottom sheet.")
                _authState.value = NativeAuthState.Idle
                return
            } catch (_: TimeoutCancellationException) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Pass 1 timed out after 25s awaiting Play Services response.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(TAG, "Pass 1 failed (${e.javaClass.simpleName}: ${e.message}). Proceeding to Pass 2...", e)
            }

            // PASS 2: Full account chooser via GetGoogleIdOption(setFilterByAuthorizedAccounts = false)
            val fallbackGoogleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webServerClientId)
                .setAutoSelectEnabled(false)
                .setNonce(noncePair.hashedNonce)
                .build()

            val pass2Request = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackGoogleIdOption)
                .build()

            try {
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 2A] Pass 2: Requesting full GetGoogleIdOption account chooser...")
                val result = withTimeout(25_000L) {
                    credentialManager.getCredential(context = activityContext, request = pass2Request)
                }
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 2B] Pass 2: Credential returned successfully! Processing result...")
                processCredentialResult(result.credential, noncePair.rawNonce)
                return
            } catch (_: GetCredentialCancellationException) {
                if (BuildConfig.DEBUG) Log.d(TAG, "User backed out of Pass 2 bottom sheet.")
                _authState.value = NativeAuthState.Idle
                return
            } catch (_: TimeoutCancellationException) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Pass 2 timed out after 25s awaiting Play Services response.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(TAG, "Pass 2 failed (${e.javaClass.simpleName}: ${e.message}). Proceeding to Pass 3...", e)
            }

            // PASS 3: Dedicated GetSignInWithGoogleOption fallback
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webServerClientId)
                .setNonce(noncePair.hashedNonce)
                .build()

            val pass3Request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            try {
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 3A] Pass 3: Launching dedicated GetSignInWithGoogleOption sheet...")
                val result = withTimeout(25_000L) {
                    credentialManager.getCredential(context = activityContext, request = pass3Request)
                }
                if (BuildConfig.DEBUG) Log.d(TAG, "[MILESTONE 3B] Pass 3: Credential returned from Play Services! Processing result now...")
                processCredentialResult(result.credential, noncePair.rawNonce)
            } catch (_: GetCredentialCancellationException) {
                if (BuildConfig.DEBUG) Log.d(TAG, "User backed out of Pass 3 native bottom sheet.")
                _authState.value = NativeAuthState.Idle
            } catch (_: TimeoutCancellationException) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Pass 3 timed out after 25s awaiting Play Services response.")
                _authState.value = NativeAuthState.Error("PLAY_SERVICES_TIMEOUT: Credential Manager did not return a token within 25s")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "CredentialManager Pass 3 failure", e)
                val exceptionName = e.javaClass.simpleName
                val typeDetail = if (e is GetCredentialException) " [type=${e.type}]" else ""
                val detailMessage = e.localizedMessage ?: e.message ?: "Unknown error"
                _authState.value = NativeAuthState.Error("$exceptionName$typeDetail: $detailMessage")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Unhandled error in launchNativeGoogleSignIn", e)
            val errDetail = e.localizedMessage ?: e.message ?: "Auth transaction failed"
            _authState.value = NativeAuthState.Error("TRANSACTION_FAILED: $errDetail")
        }
    }

    private suspend fun processCredentialResult(
        credential: androidx.credentials.Credential,
        rawNonce: String
    ) {
        when {
            credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL -> {
                try {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idTokenString = googleIdTokenCredential.idToken
                    val userEmail = googleIdTokenCredential.id
                    val userDisplayName = googleIdTokenCredential.displayName

                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Successfully unpacked Google ID Token for $userEmail")
                    }
                    _authState.value = NativeAuthState.VerifyingWithSupabase

                    if (SupabaseClientProvider.isConfigured) {
                        SupabaseClientProvider.client.auth.signInWith(IDToken) {
                            provider = Google
                            idToken = idTokenString
                            nonce = rawNonce
                        }
                    }

                    _authState.value = NativeAuthState.Success(userEmail, userDisplayName)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.e(TAG, "Failed processing Google ID Token or Supabase auth verification: ${e.message}", e)
                    }
                    val errDetail = e.localizedMessage ?: e.message ?: "Authentication failed"
                    _authState.value = NativeAuthState.Error("SUPABASE_VERIFY_ERROR: $errDetail")
                }
            }
            else -> {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "Unexpected credential type: ${credential.javaClass.simpleName} (${credential.type})")
                }
                _authState.value = NativeAuthState.Error("UNEXPECTED_CREDENTIAL: ${credential.javaClass.simpleName}")
            }
        }
    }
}

