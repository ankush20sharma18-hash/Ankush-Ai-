package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

private fun debugPrefs(context: Context) = context.getSharedPreferences(
    "$DEBUG_STORE_PREFIX${FirebaseApp.getInstance().persistenceKey}",
    Context.MODE_PRIVATE
)

private fun ensureFirebaseInitialized(context: Context) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
}

/**
 * Strictly read-only reader for the real debug token written by Firebase's DebugAppCheckProvider.
 * Never generates a custom token and always returns null in release builds.
 */
fun getAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        ensureFirebaseInitialized(context)
        debugPrefs(context).getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to read App Check debug token", e)
        null
    }
}

/**
 * Asks Firebase App Check to run once so DebugAppCheckProvider creates/loads its own stored
 * debug secret (even before sending a chat message), then returns the stored token via callback.
 * Does nothing in release builds.
 */
fun ensureAndReadAppCheckDebugToken(context: Context, onResult: (String?) -> Unit) {
    if (!BuildConfig.DEBUG) {
        onResult(null)
        return
    }
    try {
        ensureFirebaseInitialized(context)
        val existing = getAppCheckDebugToken(context)
        if (!existing.isNullOrBlank()) {
            onResult(existing)
            return
        }
        FirebaseAppCheck.getInstance().getAppCheckToken(false)
            .addOnCompleteListener {
                // Even if server exchange returns HTTP 403 (token not yet registered), Firebase's
                // DebugAppCheckProvider has already persisted the real device secret locally.
                onResult(getAppCheckDebugToken(context))
            }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to request App Check debug token initialization", e)
        onResult(null)
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        ensureFirebaseInitialized(context)

        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() is required so DebugAppCheckProviderFactory reads the token reliably.
                debugPrefs(context).edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch Intent.")
            } else {
                Log.w(
                    TAG,
                    "No debug token in Intent extra. DebugAppCheckProvider will manage the device token; view it in Settings (debug builds only)."
                )
            }

            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
