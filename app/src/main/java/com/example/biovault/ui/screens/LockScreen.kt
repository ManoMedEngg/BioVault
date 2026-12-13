package com.example.biovault.ui.screens

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.biovault.data.UserProfile

private tailrec fun Context?.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

@Composable
fun LockScreen(
    user: UserProfile,
    correctPin: String,
    biometricEnabled: Boolean,
    onUnlockSuccess: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val biometricMode = remember(context) {
        try {
            val manager = BiometricManager.from(context)
            when {
                manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    BiometricManager.BIOMETRIC_SUCCESS -> 1
                manager.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                ) == BiometricManager.BIOMETRIC_SUCCESS -> 2
                else -> 0
            }
        } catch (t: Throwable) {
            Log.w("BioVaultLock", "BiometricManager capability check failed", t)
            0
        }
    }

    fun verifyPin(pin: String) {
        if (pin == correctPin) {
            onUnlockSuccess()
        } else {
            errorText = "Incorrect PIN. Try again."
            enteredPin = ""
        }
    }

    fun launchBiometric(userInitiated: Boolean = false) {
        if (biometricMode == 0) {
            if (userInitiated) {
                errorText = "Biometric hardware unavailable. Enter your 6-digit PIN."
            }
            return
        }
        val activity = context.findFragmentActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            if (userInitiated) {
                errorText = "Unable to open biometric prompt. Enter your 6-digit PIN."
            }
            return
        }

        try {
            val executor = ContextCompat.getMainExecutor(context)
            val biometricPrompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onUnlockSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                            errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_CANCELED
                        ) {
                            errorText = "Biometric unavailable ($errString). Use 6-digit PIN."
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        errorText = "Fingerprint not recognized. Try again or use PIN."
                    }
                }
            )

            val promptBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle("BioVault Security Unlock")
                .setSubtitle("Authenticate to access biomedical operations")

            if (biometricMode == 1) {
                promptBuilder
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .setNegativeButtonText("Use PIN")
            } else {
                promptBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }

            biometricPrompt.authenticate(promptBuilder.build())
        } catch (t: Throwable) {
            Log.e("BioVaultLock", "BiometricPrompt launch failed safely", t)
            if (userInitiated) {
                errorText = "Biometric prompt failed. Please enter your 6-digit PIN."
            }
        }
    }

    LaunchedEffect(biometricEnabled, biometricMode) {
        if (biometricEnabled && biometricMode != 0) {
            launchBiometric(userInitiated = false)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_biovault_logo),
                contentDescription = "BioVault Logo",
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "BioVault Locked",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                "Welcome back, ${user.fullName} (${user.hospitalLocation})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Dot indicators
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (i in 0 until 6) {
                    val isFilled = i < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFilled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Keypad
            val buttons = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("Fingerprint", "0", "DEL")
            )

            buttons.forEach { row ->
                Row(
                    modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { label ->
                        OutlinedButton(
                            onClick = {
                                errorText = null
                                when (label) {
                                    "DEL" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                    "Fingerprint" -> launchBiometric(userInitiated = true)
                                    else -> {
                                        if (enteredPin.length < 6) {
                                            enteredPin += label
                                            if (enteredPin.length == 6) {
                                                verifyPin(enteredPin)
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .padding(4.dp)
                                .testTag("pin_key_${label.lowercase()}"),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            if (label == "Fingerprint") {
                                Icon(
                                    Icons.Default.Fingerprint,
                                    contentDescription = "Unlock with Fingerprint",
                                    tint = if (biometricMode != 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                            } else {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(20.dp))

            TextButton(
                onClick = onSwitchAccount,
                modifier = Modifier.testTag("switch_account_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Forgot PIN / Switch Account", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
