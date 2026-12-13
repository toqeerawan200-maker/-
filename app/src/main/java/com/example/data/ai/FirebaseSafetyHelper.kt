package com.example.data.ai

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/**
 * Safely ensures FirebaseApp is initialized without throwing "Default FirebaseApp is not initialized"
 * crashes if google-services.json is missing or misconfigured on an external build.
 */
object FirebaseSafetyHelper {
    private const val TAG = "FirebaseSafety"

    fun ensureInitialized(context: Context): Boolean {
        return try {
            val apps = FirebaseApp.getApps(context)
            if (apps.isNotEmpty()) {
                true
            } else {
                val app = FirebaseApp.initializeApp(context.applicationContext)
                if (app != null) {
                    true
                } else {
                    Log.w(TAG, "FirebaseApp.initializeApp returned null (google-services.json may be absent).")
                    false
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Safe Firebase initialization check failed: ${t.message}", t)
            false
        }
    }

    fun isFirebaseAvailable(context: Context): Boolean = ensureInitialized(context)
}
