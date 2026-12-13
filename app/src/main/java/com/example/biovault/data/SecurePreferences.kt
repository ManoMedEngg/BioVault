package com.example.biovault.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.biovault.ui.theme.AppFontSize
import com.example.biovault.ui.theme.AppFontStyle
import com.example.biovault.ui.theme.AppThemeMode

data class PersistedSession(
    val user: UserProfile? = null,
    val savedPin: String? = null,
    val biometricEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.NIGHT_DUTY_DARK,
    val fontSize: AppFontSize = AppFontSize.NORMAL,
    val fontStyle: AppFontStyle = AppFontStyle.CLEAN_SANS,
    val usingFallbackStorage: Boolean = false
)

class SecurePreferences(context: Context) {
    private val appContext = context.applicationContext
    private var prefs: SharedPreferences? = null
    private var isFallback = false

    @Synchronized
    private fun getPrefs(): SharedPreferences {
        prefs?.let { return it }

        val resolved = try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (t: Throwable) {
            Log.e(TAG, "EncryptedSharedPreferences failed on device keystore, falling back to private SharedPreferences", t)
            isFallback = true
            appContext.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
        }

        prefs = resolved
        return resolved
    }

    fun loadSession(): PersistedSession {
        return try {
            val sp = getPrefs()
            val fullName = sp.getString(KEY_FULL_NAME, null)
            val email = sp.getString(KEY_EMAIL, null)
            val user = if (!fullName.isNullOrBlank() && !email.isNullOrBlank()) {
                UserProfile(
                    fullName = fullName,
                    email = email,
                    mobileNumber = sp.getString(KEY_MOBILE, "") ?: "",
                    hospitalLocation = sp.getString(KEY_HOSPITAL, "Sholingur Hospital") ?: "Sholingur Hospital",
                    role = sp.getString(KEY_ROLE, "Junior Engineer") ?: "Junior Engineer"
                )
            } else {
                null
            }

            val pin = sp.getString(KEY_PIN, null)?.takeIf { it.length == 6 }
            val biometric = sp.getBoolean(KEY_BIOMETRIC_ENABLED, true)
            val themeName = sp.getString(KEY_THEME_MODE, AppThemeMode.NIGHT_DUTY_DARK.name)
            val themeMode = try {
                AppThemeMode.valueOf(themeName ?: AppThemeMode.NIGHT_DUTY_DARK.name)
            } catch (_: Exception) {
                AppThemeMode.NIGHT_DUTY_DARK
            }

            val fontSizeName = sp.getString(KEY_FONT_SIZE, AppFontSize.NORMAL.name)
            val fontSize = try {
                AppFontSize.valueOf(fontSizeName ?: AppFontSize.NORMAL.name)
            } catch (_: Exception) {
                AppFontSize.NORMAL
            }

            val fontStyleName = sp.getString(KEY_FONT_STYLE, AppFontStyle.CLEAN_SANS.name)
            val fontStyle = try {
                AppFontStyle.valueOf(fontStyleName ?: AppFontStyle.CLEAN_SANS.name)
            } catch (_: Exception) {
                AppFontStyle.CLEAN_SANS
            }

            PersistedSession(
                user = user,
                savedPin = pin,
                biometricEnabled = biometric,
                themeMode = themeMode,
                fontSize = fontSize,
                fontStyle = fontStyle,
                usingFallbackStorage = isFallback
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to read persisted session", t)
            PersistedSession()
        }
    }

    fun saveUser(user: UserProfile) {
        try {
            getPrefs().edit()
                .putString(KEY_FULL_NAME, user.fullName)
                .putString(KEY_EMAIL, user.email)
                .putString(KEY_MOBILE, user.mobileNumber)
                .putString(KEY_HOSPITAL, user.hospitalLocation)
                .putString(KEY_ROLE, user.role)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save user profile", t)
        }
    }

    fun savePinConfig(pin: String, biometricEnabled: Boolean) {
        try {
            getPrefs().edit()
                .putString(KEY_PIN, pin)
                .putBoolean(KEY_BIOMETRIC_ENABLED, biometricEnabled)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save PIN configuration", t)
        }
    }

    fun saveThemeMode(mode: AppThemeMode) {
        try {
            getPrefs().edit()
                .putString(KEY_THEME_MODE, mode.name)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save theme mode", t)
        }
    }

    fun saveFontSize(fontSize: AppFontSize) {
        try {
            getPrefs().edit()
                .putString(KEY_FONT_SIZE, fontSize.name)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save font size", t)
        }
    }

    fun saveFontStyle(fontStyle: AppFontStyle) {
        try {
            getPrefs().edit()
                .putString(KEY_FONT_STYLE, fontStyle.name)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save font style", t)
        }
    }

    fun clearSession() {
        try {
            getPrefs().edit()
                .remove(KEY_FULL_NAME)
                .remove(KEY_EMAIL)
                .remove(KEY_MOBILE)
                .remove(KEY_HOSPITAL)
                .remove(KEY_ROLE)
                .remove(KEY_PIN)
                .apply()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear session", t)
        }
    }

    companion object {
        private const val TAG = "BioVaultPrefs"
        private const val SECURE_PREFS_NAME = "biovault_secure_prefs"
        private const val FALLBACK_PREFS_NAME = "biovault_fallback_prefs"

        private const val KEY_FULL_NAME = "user_full_name"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_MOBILE = "user_mobile"
        private const val KEY_HOSPITAL = "user_hospital"
        private const val KEY_ROLE = "user_role"
        private const val KEY_PIN = "security_pin"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_FONT_STYLE = "font_style"
    }
}
