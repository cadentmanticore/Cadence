package com.cadentelite.cadence.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.cadentelite.cadence.settings.LockMethod
import com.cadentelite.cadence.settings.Settings
import java.security.MessageDigest

object AppLock {
    fun hash(pin: String): String = MessageDigest.getInstance("SHA-256").digest("cadence:$pin".toByteArray())
        .joinToString("") { "%02x".format(it) }

    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** True when the phone has a fingerprint, face or screen lock we can ask for. */
    fun systemAvailable(activity: android.content.Context): Boolean = runCatching {
        val keyguard = activity.getSystemService(android.app.KeyguardManager::class.java)
        keyguard?.isDeviceSecure == true
    }.getOrDefault(false)

    /** Never throws: a phone that can't show the prompt reports why instead of crashing the app. */
    fun prompt(activity: FragmentActivity, onSuccess: () -> Unit, onMessage: (String) -> Unit) {
        if (!systemAvailable(activity)) {
            // The screen lock was removed: don't trap the user outside their own music.
            onSuccess()
            return
        }
        runCatching {
            val prompt = BiometricPrompt(
                activity, ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL) onSuccess() else onMessage(errString.toString())
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Cadence")
            // Android 9 and 10 reject the combined authenticator flags, so use the older switch there.
            if (android.os.Build.VERSION.SDK_INT >= 30) info.setAllowedAuthenticators(authenticators)
            else {
                @Suppress("DEPRECATION")
                info.setDeviceCredentialAllowed(true)
            }
            prompt.authenticate(info.build())
        }.onFailure {
            val keyguard = activity.getSystemService(android.app.KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val fallback = keyguard?.createConfirmDeviceCredentialIntent("Unlock Cadence", null)
            @Suppress("DEPRECATION")
            if (fallback != null) runCatching { activity.startActivityForResult(fallback, REQUEST) }.onFailure { onSuccess() } else onSuccess()
        }
    }

    const val REQUEST = 4711
}

@Composable
fun LockScreen(activity: FragmentActivity, settings: Settings, onUnlock: () -> Unit) {
    val usePin = settings.lockMethod == LockMethod.PIN && settings.pinHash.isNotEmpty()
    var message by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var failures by remember { mutableIntStateOf(0) }
    var waitUntil by remember { mutableStateOf(0L) }
    fun ask() = AppLock.prompt(activity, onUnlock) { message = it }
    LaunchedEffect(Unit) { if (!usePin) ask() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Cadence is locked", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        if (usePin) {
            Text("•".repeat(pin.length).ifEmpty { "Enter your PIN" }, style = MaterialTheme.typography.headlineMedium)
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
            listOf("123", "456", "789", "⌫0✓").forEach { row ->
                Row {
                    row.forEach { key ->
                        Box(
                            Modifier.padding(8.dp).size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable {
                                when (key) {
                                    '⌫' -> pin = pin.dropLast(1)
                                    '✓' -> {
                                        val now = System.currentTimeMillis()
                                        if (now < waitUntil) message = "Wait ${(waitUntil - now) / 1000 + 1}s and try again"
                                        else if (AppLock.hash(pin) == settings.pinHash) onUnlock()
                                        else {
                                            failures++
                                            if (failures >= 5) waitUntil = now + 30_000
                                            message = "Wrong PIN"
                                            pin = ""
                                        }
                                    }
                                    else -> if (pin.length < 12) pin += key
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Text(key.toString(), style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }
            if (AppLock.systemAvailable(activity)) TextButton(onClick = ::ask) { Icon(Icons.Rounded.Fingerprint, null); Text("  Use fingerprint") }
        } else {
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            Spacer(Modifier.height(8.dp))
            Button(onClick = ::ask) { Text("Unlock") }
        }
    }
}
