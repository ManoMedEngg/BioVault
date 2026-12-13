package com.example.biovault.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FirebaseSyncHelper {
    private const val TAG = "BioVaultFirebase"

    @Volatile
    private var isAvailable: Boolean = false

    suspend fun initSafe(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val app = if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            } else {
                FirebaseApp.getInstance()
            }
            if (app != null) {
                FirebaseAuth.getInstance(app)
                FirebaseFirestore.getInstance(app)
                isAvailable = true
                Log.d(TAG, "Firebase initialized safely for project ${app.options.projectId}")
                true
            } else {
                isAvailable = false
                false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Firebase init skipped/failed safely; using Apps Script + local storage fallback", t)
            isAvailable = false
            false
        }
    }

    suspend fun mirrorActionSafe(
        action: String,
        payload: Map<String, Any>,
        user: UserProfile,
        collectionName: String = "biovault_sync_logs",
        docId: String? = null
    ) = withContext(Dispatchers.IO) {
        if (!isAvailable) return@withContext
        try {
            val auth = FirebaseAuth.getInstance()
            val uid = auth.currentUser?.uid ?: return@withContext
            val db = FirebaseFirestore.getInstance()
            val entry = hashMapOf(
                "action" to action,
                "payload" to payload,
                "userEmail" to user.email,
                "userName" to user.fullName,
                "hospital" to user.hospitalLocation,
                "role" to user.role,
                "uid" to uid,
                "timestamp" to System.currentTimeMillis()
            )
            if (!docId.isNullOrBlank()) {
                db.collection(collectionName).document(docId).set(entry)
            } else {
                db.collection(collectionName).add(entry)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Firestore mirror skipped safely for action $action", t)
        }
    }

    suspend fun deleteDocSafe(collectionName: String, docId: String) = withContext(Dispatchers.IO) {
        if (!isAvailable || docId.isBlank()) return@withContext
        try {
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) return@withContext
            FirebaseFirestore.getInstance().collection(collectionName).document(docId).delete()
        } catch (t: Throwable) {
            Log.w(TAG, "Firestore delete skipped safely for $collectionName/$docId", t)
        }
    }
}
