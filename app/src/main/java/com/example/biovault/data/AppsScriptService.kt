package com.example.biovault.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class WebhookSyncResult(
    val success: Boolean,
    val message: String,
    val responseBody: String = ""
)

object AppsScriptService {
    const val WEBHOOK_URL = "https://script.google.com/macros/s/AKfycbw3BnEn-frgnLS_jcnxvoYPHY-L135iB_jztHVA0Hxsw8UXnFyqAqmrnMthDpvst0iT/exec"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun toJsonValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is JSONObject, is JSONArray -> value
            is Map<*, *> -> {
                val obj = JSONObject()
                value.forEach { (k, v) ->
                    if (k != null) obj.put(k.toString(), toJsonValue(v))
                }
                obj
            }
            is Iterable<*> -> {
                val arr = JSONArray()
                value.forEach { arr.put(toJsonValue(it)) }
                arr
            }
            else -> value
        }
    }

    suspend fun syncToWorkspace(
        action: String,
        payload: Map<String, Any>,
        user: UserProfile,
        sheetName: String? = null
    ): WebhookSyncResult = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("action", action)
                if (!sheetName.isNullOrBlank()) {
                    put("sheet", sheetName)
                    put("sheetName", sheetName)
                }
                val payloadObj = JSONObject()
                for ((k, v) in payload) {
                    payloadObj.put(k, toJsonValue(v))
                }
                if (!sheetName.isNullOrBlank() && !payloadObj.has("sheet")) {
                    payloadObj.put("sheet", sheetName)
                }
                put("payload", payloadObj)
                put("user", JSONObject().apply {
                    put("fullName", user.fullName)
                    put("email", user.email)
                    put("mobileNumber", user.mobileNumber)
                    put("role", user.role)
                    put("hospitalLocation", user.hospitalLocation)
                })
            }

            val requestBody = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(WEBHOOK_URL)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = "HTTP ${response.code}: ${response.message}"
                    Log.e("AppsScriptService", "Sync $action failed -> $err | $body")
                    return@withContext WebhookSyncResult(false, err, body)
                }

                if (body.isNotBlank()) {
                    try {
                        val respJson = JSONObject(body)
                        val status = respJson.optString("status", "")
                        val okFlag = if (respJson.has("ok")) respJson.optBoolean("ok", true) else true
                        val successFlag = if (respJson.has("success")) respJson.optBoolean("success", true) else true
                        if (!okFlag || !successFlag || status.equals("error", ignoreCase = true)) {
                            val err = respJson.optString("error", respJson.optString("message", "Apps Script returned error"))
                            Log.e("AppsScriptService", "Apps Script rejected $action -> $err")
                            return@withContext WebhookSyncResult(false, err, body)
                        }
                    } catch (_: Exception) {
                        // Apps Script sometimes returns HTML or plain text on 302 redirect follow; HTTP 200 is treated as success unless explicit JSON error
                    }
                }

                Log.d("AppsScriptService", "Sync action $action succeeded (HTTP ${response.code})")
                WebhookSyncResult(true, "Synced to Sheet", body)
            }
        } catch (e: Exception) {
            val err = e.localizedMessage ?: e::class.java.simpleName
            Log.e("AppsScriptService", "Sync action $action failed: $err", e)
            WebhookSyncResult(false, err)
        }
    }

    suspend fun persistAndPreparePhoto(
        context: Context,
        sourceUri: Uri,
        fileName: String
    ): Pair<String?, ByteArray?> = withContext(Dispatchers.IO) {
        try {
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
            val destFile = File(photosDir, fileName)

            val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return@withContext null to null

            // Decode and downscale safely so camera photos never OOM or exceed Apps Script POST limits
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)

            var sampleSize = 1
            val maxDim = 1280
            if (boundsOpts.outWidth > maxDim || boundsOpts.outHeight > maxDim) {
                var halfW = boundsOpts.outWidth / 2
                var halfH = boundsOpts.outHeight / 2
                while ((halfW / sampleSize) >= maxDim || (halfH / sampleSize) >= maxDim) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)

            val finalBytes = if (bitmap != null) {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                bitmap.recycle()
                out.toByteArray()
            } else {
                rawBytes
            }

            FileOutputStream(destFile).use { it.write(finalBytes) }
            destFile.absolutePath to finalBytes
        } catch (t: Throwable) {
            Log.e("AppsScriptService", "Failed to persist/compress photo", t)
            null to null
        }
    }

    suspend fun uploadPhotoBytes(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        user: UserProfile
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        try {
            val base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val jsonBody = JSONObject().apply {
                put("action", "UPLOAD_PHOTO")
                put("payload", JSONObject().apply {
                    put("fileName", fileName)
                    put("mimeType", mimeType)
                    put("base64Data", base64Data)
                })
                put("user", JSONObject().apply {
                    put("fullName", user.fullName)
                    put("email", user.email)
                    put("role", user.role)
                    put("hospitalLocation", user.hospitalLocation)
                })
            }

            val requestBody = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(WEBHOOK_URL)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext null to "HTTP ${response.code}: ${response.message}"
                }
                try {
                    val json = JSONObject(bodyString)
                    val url = json.optString("url", "")
                        .ifEmpty { json.optString("fileUrl", "") }
                        .ifEmpty { json.optString("driveUrl", "") }
                    if (url.isNotEmpty()) {
                        return@withContext url to null
                    }
                    val err = json.optString("error", "No Drive URL returned")
                    null to err
                } catch (e: Exception) {
                    null to "Invalid response from Drive webhook"
                }
            }
        } catch (e: Exception) {
            Log.e("AppsScriptService", "Photo upload failed", e)
            null to (e.localizedMessage ?: "Upload failed")
        }
    }
}
