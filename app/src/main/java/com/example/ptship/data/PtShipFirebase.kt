package com.example.ptship.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

// Cấu hình Firebase dùng chung cho App Khách hàng, App Tài xế & App Cửa hàng
object PtShipFirebase {
    private const val TAG = "PtShipFirebase"
    const val APP_NAME = "ptship_shared"
    const val PROJECT_ID = "vast-spirit-ff6vf"
    const val APP_ID = "1:77542044043:web:a91d9580ecde89984abf8e"
    const val API_KEY = "AIzaSyDond248HzofY0ax9jspw_1htnfNiqLMwA"
    const val AUTH_DOMAIN = "vast-spirit-ff6vf.firebaseapp.com"
    const val DATABASE_ID = "ai-studio-f7a6d9a0-ce37-4c8d-b03a-08a521823fbf"

    @Volatile
    private var firestoreInstance: FirebaseFirestore? = null

    @Volatile
    private var authInstance: FirebaseAuth? = null

    @Volatile
    var lastInitError: String? = null
        private set

    fun init(context: Context): FirebaseFirestore? {
        if (firestoreInstance != null) return firestoreInstance
        return synchronized(this) {
            if (firestoreInstance != null) return@synchronized firestoreInstance
            try {
                val appContext = context.applicationContext
                val options = FirebaseOptions.Builder()
                    .setProjectId(PROJECT_ID)
                    .setApplicationId(APP_ID)
                    .setApiKey(API_KEY)
                    .setGcmSenderId("77542044043")
                    .setStorageBucket("$PROJECT_ID.firebasestorage.app")
                    .build()

                val existing = FirebaseApp.getApps(appContext).firstOrNull { it.name == APP_NAME }
                val firebaseApp = existing ?: FirebaseApp.initializeApp(appContext, options, APP_NAME)

                // Ensure default app is also initialized if missing
                if (FirebaseApp.getApps(appContext).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) {
                    try {
                        FirebaseApp.initializeApp(appContext, options)
                    } catch (_: Exception) {
                    }
                }

                // Initialize Firebase Auth
                val auth = FirebaseAuth.getInstance(firebaseApp)
                authInstance = auth
                if (auth.currentUser == null) {
                    try {
                        auth.signInAnonymously().addOnFailureListener { e ->
                            Log.w(TAG, "Anonymous sign-in skipped/failed: ${e.message}")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Anonymous sign-in attempt exception: ${e.message}")
                    }
                }

                // Initialize Firestore with specific database ID: "ai-studio-f7a6d9a0-ce37-4c8d-b03a-08a521823fbf"
                firestoreInstance = FirebaseFirestore.getInstance(firebaseApp, DATABASE_ID)
                lastInitError = null
                firestoreInstance
            } catch (e: Exception) {
                lastInitError = e.localizedMessage ?: e.javaClass.simpleName
                Log.e(TAG, "Firebase initialization error: $lastInitError", e)
                null
            }
        }
    }

    fun getDb(): FirebaseFirestore? = firestoreInstance
    fun getAuth(): FirebaseAuth? = authInstance
}
