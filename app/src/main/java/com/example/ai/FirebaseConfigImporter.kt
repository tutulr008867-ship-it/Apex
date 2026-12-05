package com.example.ai

import android.content.Context
import android.net.Uri
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONObject

object FirebaseConfigImporter {
    private const val PREFS_NAME = "firebase_runtime_config"
    private const val K_APP_ID = "app_id"
    private const val K_API_KEY = "api_key"
    private const val K_PROJECT_ID = "project_id"
    private const val K_SENDER_ID = "sender_id"
    private const val K_STORAGE_BUCKET = "storage_bucket"

    data class ParsedFirebaseConfig(
        val applicationId: String,
        val apiKey: String,
        val projectId: String,
        val gcmSenderId: String?,
        val storageBucket: String?
    ) {
        fun toFirebaseOptions(): FirebaseOptions {
            val builder = FirebaseOptions.Builder()
                .setApplicationId(applicationId)
                .setApiKey(apiKey)
                .setProjectId(projectId)
            if (!gcmSenderId.isNullOrBlank()) {
                builder.setGcmSenderId(gcmSenderId)
            }
            if (!storageBucket.isNullOrBlank()) {
                builder.setStorageBucket(storageBucket)
            }
            return builder.build()
        }
    }

    fun parseGoogleServicesJson(rawJson: String, packageName: String): ParsedFirebaseConfig {
        val root = JSONObject(rawJson.trim())
        val projectInfo = root.optJSONObject("project_info")
            ?: throw IllegalArgumentException("Missing 'project_info' in google-services.json.")

        val projectId = projectInfo.optString("project_id").trim()
        val projectNumber = projectInfo.optString("project_number").trim().takeIf { it.isNotEmpty() }
        val storageBucket = projectInfo.optString("storage_bucket").trim().takeIf { it.isNotEmpty() }

        val clients = root.optJSONArray("client")
            ?: throw IllegalArgumentException("Missing 'client' array in google-services.json.")
        if (clients.length() == 0) {
            throw IllegalArgumentException("No Android clients found in google-services.json.")
        }

        var selectedClient: JSONObject? = null
        for (i in 0 until clients.length()) {
            val candidate = clients.optJSONObject(i) ?: continue
            val pkg = candidate.optJSONObject("client_info")
                ?.optJSONObject("android_client_info")
                ?.optString("package_name")
                ?.trim()
            if (pkg == packageName) {
                selectedClient = candidate
                break
            }
        }
        val client = selectedClient ?: clients.getJSONObject(0)

        val appId = client.optJSONObject("client_info")
            ?.optString("mobilesdk_app_id")
            ?.trim()
            .orEmpty()
        if (appId.isBlank()) {
            throw IllegalArgumentException("Missing 'mobilesdk_app_id' in google-services.json.")
        }

        val apiKeys = client.optJSONArray("api_key")
        val apiKey = if (apiKeys != null && apiKeys.length() > 0) {
            apiKeys.optJSONObject(0)?.optString("current_key")?.trim().orEmpty()
        } else {
            ""
        }
        if (apiKey.isBlank() || projectId.isBlank()) {
            throw IllegalArgumentException("Missing 'current_key' or 'project_id' in google-services.json.")
        }

        return ParsedFirebaseConfig(
            applicationId = appId,
            apiKey = apiKey,
            projectId = projectId,
            gcmSenderId = projectNumber,
            storageBucket = storageBucket
        )
    }

    fun saveAndInitialize(context: Context, rawJson: String): Result<String> {
        return runCatching {
            val parsed = parseGoogleServicesJson(rawJson, context.packageName)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(K_APP_ID, parsed.applicationId)
                .putString(K_API_KEY, parsed.apiKey)
                .putString(K_PROJECT_ID, parsed.projectId)
                .putString(K_SENDER_ID, parsed.gcmSenderId.orEmpty())
                .putString(K_STORAGE_BUCKET, parsed.storageBucket.orEmpty())
                .commit()

            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext, parsed.toFirebaseOptions())
            }
            configureAppCheck(appContext, null)
            parsed.projectId
        }
    }

    fun readUriText(context: Context, uri: Uri): Result<String> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Unable to read selected file.")
        }
    }

    fun loadSavedOptions(context: Context): FirebaseOptions? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val appId = prefs.getString(K_APP_ID, "").orEmpty().trim()
        val apiKey = prefs.getString(K_API_KEY, "").orEmpty().trim()
        val projectId = prefs.getString(K_PROJECT_ID, "").orEmpty().trim()
        if (appId.isBlank() || apiKey.isBlank() || projectId.isBlank()) return null

        val senderId = prefs.getString(K_SENDER_ID, "").orEmpty().trim().takeIf { it.isNotEmpty() }
        val bucket = prefs.getString(K_STORAGE_BUCKET, "").orEmpty().trim().takeIf { it.isNotEmpty() }
        return ParsedFirebaseConfig(
            applicationId = appId,
            apiKey = apiKey,
            projectId = projectId,
            gcmSenderId = senderId,
            storageBucket = bucket
        ).toFirebaseOptions()
    }

    fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
        val appContext = context.applicationContext
        FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }
        FirebaseApp.initializeApp(appContext)?.let { return it }
        val saved = loadSavedOptions(appContext) ?: return null
        return FirebaseApp.initializeApp(appContext, saved)
    }

    fun isFirebaseConfigured(context: Context): Boolean {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) return true
        val resId = appContext.resources.getIdentifier("google_app_id", "string", appContext.packageName)
        if (resId != 0) return true
        return loadSavedOptions(appContext) != null
    }
}
